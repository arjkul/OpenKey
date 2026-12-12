package com.example

import android.app.Application
import com.example.data.local.HandyKeyDatabase
import com.example.data.preferences.KeyboardPreferencesRepository
import com.example.data.repository.HandyKeyRepository
import com.example.speech.AiCoreSpeechEngine
import com.example.speech.AiCoreTextPolishService
import com.example.speech.AndroidOnDeviceSpeechEngine
import com.example.speech.LocalSherpaOnnxSpeechEngine
import com.example.speech.LocalTranscriptPolishPipeline
import com.example.speech.LocalVoskSpeechEngine
import com.example.speech.ModelDownloadManager
import com.example.speech.SampleSpeechAudioProvider
import com.example.speech.SpeechEngineRouter

class HandyKeyAppContainer(application: Application) {
    private val context = application.applicationContext

    val database: HandyKeyDatabase = HandyKeyDatabase.getInstance(context)
    val preferencesRepository = KeyboardPreferencesRepository(context)
    val repository = HandyKeyRepository(
        transcriptionDao = database.transcriptionDao(),
        downloadedModelDao = database.downloadedModelDao(),
        dictionaryRuleDao = database.dictionaryRuleDao(),
        preferences = preferencesRepository
    )
    val aiCoreSpeechEngine = AiCoreSpeechEngine(context)
    val localSherpaOnnxSpeechEngine = LocalSherpaOnnxSpeechEngine()
    val localVoskSpeechEngine = LocalVoskSpeechEngine()
    val androidFallbackEngine = AndroidOnDeviceSpeechEngine(context)
    val speechEngineRouter = SpeechEngineRouter(
        aiCoreSpeechEngine = aiCoreSpeechEngine,
        localSherpaOnnxSpeechEngine = localSherpaOnnxSpeechEngine,
        localVoskSpeechEngine = localVoskSpeechEngine,
        androidFallbackEngine = androidFallbackEngine,
        repository = repository
    )
    val aiCoreTextPolishService = AiCoreTextPolishService(context)
    val polishPipeline = LocalTranscriptPolishPipeline(
        repository = repository,
        aiCorePolishService = aiCoreTextPolishService
    )
    val modelDownloadManager = ModelDownloadManager(
        context = context,
        repository = repository
    )
    val sampleSpeechAudioProvider = SampleSpeechAudioProvider(context)
}

class HandyKeyApplication : Application() {
    lateinit var container: HandyKeyAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = HandyKeyAppContainer(this)
    }
}
