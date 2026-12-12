package com.example.speech

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Streams .onnx protobuf files using a bounded 64 KB buffer to locate any
 * TensorProto external_data "location" filenames (e.g. "encoder.onnx.data").
 *
 * Checking these references before initializing native ONNX Runtime prevents
 * uncaught C++ Ort::Exception -> SIGABRT crashes when external weight files
 * are missing or partially downloaded.
 */
object OnnxExternalDataInspector {

    // Protobuf wire encoding for StringStringEntryProto { key = "location", value = ... }:
    // field 1 (wire type 2): 0x0a, length 8: 0x08, "location", field 2 (wire type 2): 0x12
    private val LOCATION_KEY_PATTERN = byteArrayOf(
        0x0a, 0x08,
        'l'.code.toByte(), 'o'.code.toByte(), 'c'.code.toByte(), 'a'.code.toByte(),
        't'.code.toByte(), 'i'.code.toByte(), 'o'.code.toByte(), 'n'.code.toByte(),
        0x12
    )

    private const val CHUNK_SIZE = 64 * 1024
    private const val OVERLAP_SIZE = 512

    fun extractExternalDataLocations(onnxFile: File): Set<String> {
        if (!onnxFile.exists() || !onnxFile.isFile) return emptySet()
        val results = LinkedHashSet<String>()
        val buffer = ByteArray(CHUNK_SIZE + OVERLAP_SIZE)
        var carryLen = 0

        BufferedInputStream(FileInputStream(onnxFile), CHUNK_SIZE).use { input ->
            while (true) {
                val bytesRead = input.read(buffer, carryLen, CHUNK_SIZE)
                if (bytesRead <= 0) break
                val totalLen = carryLen + bytesRead
                scanBuffer(buffer, totalLen, results)

                carryLen = minOf(OVERLAP_SIZE, totalLen)
                if (carryLen > 0) {
                    System.arraycopy(buffer, totalLen - carryLen, buffer, 0, carryLen)
                }
            }
        }
        return results
    }

    /**
     * Checks all .onnx files inside [modelDir] and returns any referenced external
     * weight filenames that are missing or empty on disk.
     */
    fun findMissingExternalDataFiles(modelDir: File): List<String> {
        if (!modelDir.exists() || !modelDir.isDirectory) return emptyList()
        val missing = LinkedHashSet<String>()
        val onnxFiles = modelDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) }
            .toList()

        for (onnxFile in onnxFiles) {
            val parent = onnxFile.parentFile ?: modelDir
            val refs = runCatching { extractExternalDataLocations(onnxFile) }.getOrDefault(emptySet())
            for (relPath in refs) {
                val target = File(parent, relPath)
                if (!target.exists() || !target.isFile || target.length() <= 0L) {
                    missing.add(relPath)
                }
            }
        }
        return missing.toList()
    }

    private fun scanBuffer(buf: ByteArray, length: Int, out: MutableSet<String>) {
        val patLen = LOCATION_KEY_PATTERN.size
        var i = 0
        val limit = length - patLen - 2
        while (i <= limit) {
            if (buf[i] == LOCATION_KEY_PATTERN[0] && matchesPattern(buf, i)) {
                val varintStart = i + patLen
                val decoded = readVarint(buf, varintStart, length)
                if (decoded != null) {
                    val strLen = decoded.first
                    val strStart = decoded.second
                    if (strLen in 1..255 && strStart + strLen <= length) {
                        val candidate = String(buf, strStart, strLen, Charsets.UTF_8)
                        if (isPlausibleExternalDataPath(candidate)) {
                            out.add(candidate)
                        }
                        i = strStart + strLen
                        continue
                    }
                }
            }
            i++
        }
    }

    private fun matchesPattern(buf: ByteArray, offset: Int): Boolean {
        for (j in 1 until LOCATION_KEY_PATTERN.size) {
            if (buf[offset + j] != LOCATION_KEY_PATTERN[j]) return false
        }
        return true
    }

    private fun readVarint(buf: ByteArray, offset: Int, limit: Int): Pair<Int, Int>? {
        var result = 0
        var shift = 0
        var pos = offset
        while (pos < limit && shift < 28) {
            val b = buf[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) {
                return result to pos
            }
            shift += 7
        }
        return null
    }

    private fun isPlausibleExternalDataPath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains("..")) return false
        if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) {
            return false
        }
        if (path.any { it.code < 0x20 || it.code >= 0x7F || it == '\n' || it == '\r' || it == ' ' }) {
            return false
        }
        return path.contains('.')
    }
}
