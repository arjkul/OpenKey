package com.example.speech

import android.content.Context
import android.util.Log
import com.example.data.model.ModelFileSpec
import com.example.data.model.SherpaModelArchitecture
import com.example.data.model.SpeechEngineType
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelSpec
import com.example.data.repository.HandyKeyRepository
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

sealed interface LocalDownloadState {
    data object Idle : LocalDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedMb: Float,
        val totalMb: Float,
        val detailLabel: String = ""
    ) : LocalDownloadState
    data object Extracting : LocalDownloadState
    data class Error(val message: String) : LocalDownloadState
}

sealed interface HuggingFaceImportResult {
    data class Success(val spec: SpeechModelSpec) : HuggingFaceImportResult
    data class Error(val message: String) : HuggingFaceImportResult
}

class ModelDownloadManager(
    private val context: Context,
    private val repository: HandyKeyRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _downloadStates = MutableStateFlow<Map<String, LocalDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, LocalDownloadState>> = _downloadStates.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    private fun modelsRootDir(): File = File(context.filesDir, "offline_models").apply { mkdirs() }

    fun startDownload(spec: SpeechModelSpec, autoActivateOnComplete: Boolean = true) {
        if (activeJobs[spec.id]?.isActive == true) return
        if (spec.downloadFiles.isEmpty() && spec.downloadUrl.isNullOrBlank()) return

        val job = scope.launch {
            val targetDir = File(modelsRootDir(), spec.id)
            val zipFile = File(modelsRootDir(), "${spec.id}.zip.tmp")

            try {
                if (spec.downloadFiles.isNotEmpty()) {
                    downloadMultiFileHuggingFaceModel(spec, targetDir)
                    val totalBytes = calculateDirectorySize(targetDir)
                    repository.markModelDownloaded(
                        modelId = spec.id,
                        directoryPath = targetDir.absolutePath,
                        sizeBytes = totalBytes,
                        displayName = spec.displayName,
                        engineType = spec.engineType,
                        sherpaArchitecture = spec.sherpaArchitecture,
                        huggingFaceRepo = spec.huggingFaceRepo,
                        languageCode = spec.languageCode
                    )
                } else {
                    val url = spec.downloadUrl!!
                    downloadSingleZipModel(spec, url, zipFile, targetDir)
                    val resolvedModelDir = LocalVoskSpeechEngine.locateVoskModelDir(targetDir)
                        ?: resolveExtractedModelRoot(targetDir)
                    val totalBytes = calculateDirectorySize(targetDir)
                    repository.markModelDownloaded(
                        modelId = spec.id,
                        directoryPath = resolvedModelDir.absolutePath,
                        sizeBytes = totalBytes,
                        displayName = spec.displayName,
                        engineType = spec.engineType,
                        languageCode = spec.languageCode
                    )
                }

                if (autoActivateOnComplete) {
                    repository.preferences.setActiveModelId(spec.id)
                }
                clearState(spec.id)
            } catch (ce: CancellationException) {
                zipFile.delete()
                targetDir.deleteRecursively()
                clearState(spec.id)
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed downloading model ${spec.id}", t)
                zipFile.delete()
                targetDir.deleteRecursively()
                updateState(
                    spec.id,
                    LocalDownloadState.Error(t.message ?: "Download failed. Check your connection.")
                )
            } finally {
                activeJobs.remove(spec.id)
            }
        }
        activeJobs[spec.id] = job
    }

    /**
     * Queries the public Hugging Face Model API for any Sherpa-ONNX compatible repository
     * (Cohere Transcribe, Parakeet/Transducer, Moonshine, Whisper, SenseVoice) and
     * builds a downloadable SpeechModelSpec automatically.
     */
    suspend fun resolveCustomHuggingFaceRepo(
        rawInput: String,
        languageCode: String = SpeechLanguageCatalog.AUTO
    ): HuggingFaceImportResult = withContext(Dispatchers.IO) {
        val repoId = rawInput.trim()
            .removePrefix("https://huggingface.co/")
            .removePrefix("http://huggingface.co/")
            .trim('/')
            .split("/tree/").first()
            .split("/blob/").first()

        if (!repoId.contains("/") || repoId.split("/").size != 2) {
            return@withContext HuggingFaceImportResult.Error(
                "Enter a valid Hugging Face repo like owner/model-name"
            )
        }

        try {
            val apiUrl = "https://huggingface.co/api/models/$repoId"
            val request = Request.Builder().url(apiUrl).build()
            val bodyJson = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext HuggingFaceImportResult.Error(
                        "Hugging Face repo not found (HTTP ${response.code})"
                    )
                }
                response.body?.string().orEmpty()
            }

            val root = JSONObject(bodyJson)
            val siblings = root.optJSONArray("siblings")
                ?: return@withContext HuggingFaceImportResult.Error("No files listed in this Hugging Face repo.")

            val fileNames = buildList {
                for (i in 0 until siblings.length()) {
                    val name = siblings.optJSONObject(i)?.optString("rfilename").orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }

            val tokensFile = fileNames.firstOrNull { it.endsWith("tokens.txt", ignoreCase = true) }
                ?: return@withContext HuggingFaceImportResult.Error(
                    "This repo does not contain a Sherpa-ONNX tokens.txt file."
                )

            val onnxFiles = fileNames.filter { it.endsWith(".onnx", ignoreCase = true) }
            if (onnxFiles.isEmpty()) {
                return@withContext HuggingFaceImportResult.Error(
                    "No .onnx model files found in $repoId."
                )
            }

            val lowerRepo = repoId.lowercase()
            val selectedFiles = mutableListOf<String>()
            val arch: SherpaModelArchitecture

            val hasPreprocess = onnxFiles.any { it.contains("preprocess", ignoreCase = true) }
            val hasUncached = onnxFiles.any { it.contains("uncached_decode", ignoreCase = true) }
            val hasJoiner = onnxFiles.any { it.contains("joiner", ignoreCase = true) }
            val hasEncoder = onnxFiles.any { it.contains("encoder", ignoreCase = true) }
            val hasDecoder = onnxFiles.any { it.contains("decoder", ignoreCase = true) }

            when {
                hasPreprocess && hasUncached -> {
                    arch = SherpaModelArchitecture.MOONSHINE
                    pickPreferredOnnx(onnxFiles, "preprocess")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "encode")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "uncached_decode")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "cached_decode")?.let { selectedFiles.add(it) }
                }
                hasJoiner && hasEncoder && hasDecoder -> {
                    arch = SherpaModelArchitecture.NEMO_TRANSDUCER
                    pickPreferredOnnx(onnxFiles, "encoder")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "decoder")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "joiner")?.let { selectedFiles.add(it) }
                }
                lowerRepo.contains("cohere") && hasEncoder && hasDecoder -> {
                    arch = SherpaModelArchitecture.COHERE_TRANSCRIBE
                    pickPreferredOnnx(onnxFiles, "encoder")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "decoder")?.let { selectedFiles.add(it) }
                }
                hasEncoder && hasDecoder -> {
                    arch = SherpaModelArchitecture.WHISPER
                    pickPreferredOnnx(onnxFiles, "encoder")?.let { selectedFiles.add(it) }
                    pickPreferredOnnx(onnxFiles, "decoder")?.let { selectedFiles.add(it) }
                }
                lowerRepo.contains("dolphin") -> {
                    arch = SherpaModelArchitecture.DOLPHIN_CTC
                    val single = pickPreferredOnnx(onnxFiles, "model") ?: onnxFiles.first()
                    selectedFiles.add(single)
                }
                else -> {
                    arch = SherpaModelArchitecture.SENSE_VOICE
                    val single = pickPreferredOnnx(onnxFiles, "model") ?: onnxFiles.first()
                    selectedFiles.add(single)
                }
            }

            // Include matching external .onnx.data / .weights files if present
            val externalData = fileNames.filter { candidate ->
                selectedFiles.any { onnx -> candidate.startsWith("$onnx.") || candidate.endsWith(".data") }
            }
            selectedFiles.addAll(externalData)
            selectedFiles.add(tokensFile)

            val distinctFiles = selectedFiles.distinct().map { file ->
                ModelFileSpec(
                    fileName = file,
                    url = "https://huggingface.co/$repoId/resolve/main/$file"
                )
            }

            val safeId = "hf_custom_" + repoId.lowercase().replace(Regex("[^a-z0-9]+"), "_")
            val shortName = repoId.substringAfter('/')
            val normalizedLang = languageCode.ifBlank { SpeechLanguageCatalog.AUTO }
            val langDisplay = SpeechLanguageCatalog.findByCode(normalizedLang).displayName
            val spec = SpeechModelSpec(
                id = safeId,
                displayName = shortName,
                shortBadge = "HF",
                subtitle = "Hugging Face · ${arch.name.replace('_', ' ')} · $repoId",
                engineType = SpeechEngineType.SHERPA_ONNX,
                languageCode = normalizedLang,
                languageLabel = langDisplay,
                sizeMb = 120,
                downloadFiles = distinctFiles,
                sherpaArchitecture = arch,
                huggingFaceRepo = repoId
            )

            HuggingFaceImportResult.Success(spec)
        } catch (t: Throwable) {
            HuggingFaceImportResult.Error(t.message ?: "Failed querying Hugging Face API")
        }
    }

    private fun pickPreferredOnnx(onnxFiles: List<String>, keyword: String): String? {
        val matching = onnxFiles.filter { it.contains(keyword, ignoreCase = true) }
        return matching.firstOrNull {
            it.contains("int8", ignoreCase = true) || it.contains("int4", ignoreCase = true)
        } ?: matching.firstOrNull()
    }

    private suspend fun downloadMultiFileHuggingFaceModel(
        spec: SpeechModelSpec,
        targetDir: File
    ) {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        val queue = ArrayDeque<ModelFileSpec>()
        val queuedNames = LinkedHashSet<String>()

        fun enqueueIfNew(fileSpec: ModelFileSpec) {
            val normalized = fileSpec.fileName.trimStart('/')
            if (normalized.isNotBlank() && !normalized.contains("..") && queuedNames.add(normalized)) {
                queue.addLast(fileSpec.copy(fileName = normalized))
            }
        }

        spec.downloadFiles.forEach { enqueueIfNew(it) }

        // Auto-discover any companion external weight files (.onnx.data, .onnx_data, .data) from HF repo metadata
        val repoId = spec.huggingFaceRepo
        if (!repoId.isNullOrBlank()) {
            val repoSiblings = runCatching { fetchHuggingFaceSiblings(repoId) }.getOrDefault(emptyList())
            val onnxPrefixes = spec.downloadFiles
                .map { it.fileName.trimStart('/') }
                .filter { it.endsWith(".onnx", ignoreCase = true) }

            for (sibling in repoSiblings) {
                val matchesOnnxExternal = onnxPrefixes.any { onnx ->
                    sibling.startsWith("$onnx.") ||
                        sibling.startsWith("${onnx}_") ||
                        sibling.endsWith(".onnx.data", ignoreCase = true) ||
                        sibling.endsWith(".onnx_data", ignoreCase = true) ||
                        sibling.endsWith(".weights", ignoreCase = true) ||
                        sibling.endsWith(".data", ignoreCase = true)
                }
                if (matchesOnnxExternal) {
                    enqueueIfNew(
                        ModelFileSpec(
                            fileName = sibling,
                            url = "https://huggingface.co/$repoId/resolve/main/$sibling"
                        )
                    )
                }
            }
        }

        var completedBytesBeforeCurrent = 0L
        val estimatedTotalBytes = (spec.sizeMb.coerceAtLeast(1) * 1024L * 1024L)
        var completedCount = 0

        while (queue.isNotEmpty()) {
            val fileSpec = queue.removeFirst()
            val totalPlanned = completedCount + 1 + queue.size
            val outFile = safeResolveTargetFile(targetDir, fileSpec.fileName)
            outFile.parentFile?.mkdirs()
            val label = "File ${completedCount + 1}/$totalPlanned: ${outFile.name}"

            val request = Request.Builder().url(fileSpec.url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Hugging Face returned HTTP ${response.code} for ${fileSpec.fileName}")
                }
                val body = response.body ?: throw IllegalStateException("Empty body for ${fileSpec.fileName}")
                val fileLength = body.contentLength()
                var fileDownloaded = 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            fileDownloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                val overallBytes = completedBytesBeforeCurrent + fileDownloaded
                                val denom = maxOf(
                                    estimatedTotalBytes,
                                    overallBytes + (fileLength - fileDownloaded).coerceAtLeast(0L)
                                )
                                val progress = (overallBytes.toFloat() / denom.toFloat()).coerceIn(0f, 0.99f)
                                updateState(
                                    spec.id,
                                    LocalDownloadState.Downloading(
                                        progress = progress,
                                        downloadedMb = overallBytes / (1024f * 1024f),
                                        totalMb = denom / (1024f * 1024f),
                                        detailLabel = label
                                    )
                                )
                            }
                        }
                    }
                }
                completedBytesBeforeCurrent += fileDownloaded
            }
            completedCount++

            // Inspect downloaded .onnx graph for any external data references (e.g. encoder.onnx.data)
            if (outFile.name.endsWith(".onnx", ignoreCase = true) && !repoId.isNullOrBlank()) {
                val onnxParentRel = fileSpec.fileName.substringBeforeLast('/', missingDelimiterValue = "")
                val referencedExternal = OnnxExternalDataInspector.extractExternalDataLocations(outFile)
                for (externalRef in referencedExternal) {
                    val repoRelPath = if (onnxParentRel.isBlank()) {
                        externalRef
                    } else {
                        "$onnxParentRel/$externalRef"
                    }
                    enqueueIfNew(
                        ModelFileSpec(
                            fileName = repoRelPath,
                            url = "https://huggingface.co/$repoId/resolve/main/$repoRelPath"
                        )
                    )
                }
            }
        }

        val missingExternal = OnnxExternalDataInspector.findMissingExternalDataFiles(targetDir)
        if (missingExternal.isNotEmpty()) {
            throw IllegalStateException(
                "Missing ONNX external weight file(s): ${missingExternal.joinToString(", ")}"
            )
        }
    }

    private fun fetchHuggingFaceSiblings(repoId: String): List<String> {
        val request = Request.Builder()
            .url("https://huggingface.co/api/models/$repoId")
            .build()
        val bodyJson = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        val root = JSONObject(bodyJson)
        val siblings = root.optJSONArray("siblings") ?: return emptyList()
        return buildList {
            for (i in 0 until siblings.length()) {
                val name = siblings.optJSONObject(i)?.optString("rfilename").orEmpty()
                if (name.isNotBlank()) add(name)
            }
        }
    }

    private fun safeResolveTargetFile(targetDir: File, relativePath: String): File {
        val clean = relativePath.trimStart('/')
        val candidate = File(targetDir, clean)
        val canonicalRoot = targetDir.canonicalPath
        val canonicalCandidate = candidate.canonicalPath
        if (!canonicalCandidate.startsWith(canonicalRoot + File.separator)) {
            throw SecurityException("Blocked unsafe model file path: $relativePath")
        }
        return candidate
    }

    private suspend fun downloadSingleZipModel(
        spec: SpeechModelSpec,
        url: String,
        zipFile: File,
        targetDir: File
    ) {
        updateState(spec.id, LocalDownloadState.Downloading(0f, 0f, spec.sizeMb.toFloat()))
        val request = Request.Builder().url(url).build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server returned HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Empty download response")
            val contentLength = body.contentLength()
            val totalMb = if (contentLength > 0L) {
                contentLength / (1024f * 1024f)
            } else {
                spec.sizeMb.toFloat().coerceAtLeast(1f)
            }

            var downloadedBytes = 0L
            var lastEmitTime = 0L

            body.byteStream().use { input ->
                FileOutputStream(zipFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 120L) {
                            lastEmitTime = now
                            val progress = if (contentLength > 0L) {
                                (downloadedBytes.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            } else {
                                (downloadedBytes / (totalMb * 1024f * 1024f)).coerceIn(0f, 0.95f)
                            }
                            updateState(
                                spec.id,
                                LocalDownloadState.Downloading(
                                    progress = progress,
                                    downloadedMb = downloadedBytes / (1024f * 1024f),
                                    totalMb = totalMb
                                )
                            )
                        }
                    }
                }
            }
        }

        updateState(spec.id, LocalDownloadState.Extracting)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        unzipSafely(zipFile, targetDir)
        zipFile.delete()
    }

    fun cancelDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        clearState(modelId)
    }

    suspend fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        File(modelsRootDir(), modelId).deleteRecursively()
        File(modelsRootDir(), "$modelId.zip.tmp").delete()
        repository.removeDownloadedModelRecord(modelId)
    }

    private fun unzipSafely(zipFile: File, destinationDir: File) {
        val canonicalDest = destinationDir.canonicalPath
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destinationDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest + File.separator) &&
                    outFile.canonicalPath != canonicalDest
                ) {
                    throw SecurityException("Blocked unsafe zip entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun resolveExtractedModelRoot(targetDir: File): File {
        val children = targetDir.listFiles()
            ?.filter { !it.name.startsWith(".") && it.name != "__MACOSX" }
            .orEmpty()
        if (children.size == 1 && children.first().isDirectory) {
            return children.first()
        }
        return targetDir
    }

    private fun calculateDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun updateState(modelId: String, state: LocalDownloadState) {
        _downloadStates.update { it + (modelId to state) }
    }

    private fun clearState(modelId: String) {
        _downloadStates.update { it - modelId }
    }

    companion object {
        private const val TAG = "ModelDownloadManager"
    }
}
