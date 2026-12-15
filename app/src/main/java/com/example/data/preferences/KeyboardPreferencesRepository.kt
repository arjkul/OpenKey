package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.DefaultKeyboardView
import com.example.data.model.DictationTriggerMode
import com.example.data.model.PostProcessingStrictness
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.handyKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "handykey_preferences"
)

data class KeyboardPreferences(
    val activeModelId: String = SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN,
    val speechLanguageCode: String = SpeechLanguageCatalog.AUTO,
    val triggerMode: DictationTriggerMode = DictationTriggerMode.TAP_TO_TOGGLE,
    val defaultKeyboardView: DefaultKeyboardView = DefaultKeyboardView.SMART_CONTEXT,
    val floatingMicWidgetEnabled: Boolean = true,
    val floatingMicOffsetXFraction: Float = 0f,
    val floatingMicOffsetYDp: Float = 0f,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val removeFillerWords: Boolean = true,
    val autoProofreadWithAiCore: Boolean = false,
    val postProcessingStrictness: PostProcessingStrictness = PostProcessingStrictness.STRICT,
    val livePartialComposing: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val autoSpaceAfterCommit: Boolean = true
)

class KeyboardPreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
        val SPEECH_LANGUAGE_CODE = stringPreferencesKey("speech_language_code")
        val TRIGGER_MODE = stringPreferencesKey("trigger_mode")
        val DEFAULT_KEYBOARD_VIEW = stringPreferencesKey("default_keyboard_view")
        val FLOATING_MIC_WIDGET = booleanPreferencesKey("floating_mic_widget_enabled")
        val FLOATING_MIC_OFFSET_X = floatPreferencesKey("floating_mic_offset_x_fraction")
        val FLOATING_MIC_OFFSET_Y = floatPreferencesKey("floating_mic_offset_y_dp")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val REMOVE_FILLER_WORDS = booleanPreferencesKey("remove_filler_words")
        val AUTO_PROOFREAD = booleanPreferencesKey("auto_proofread_aicore")
        val POST_PROCESSING_STRICTNESS = stringPreferencesKey("post_processing_strictness")
        val LIVE_PARTIAL_COMPOSING = booleanPreferencesKey("live_partial_composing")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val AUTO_SPACE = booleanPreferencesKey("auto_space_after_commit")
    }

    val preferencesFlow: Flow<KeyboardPreferences> = context.handyKeyDataStore.data.map { prefs ->
        KeyboardPreferences(
            activeModelId = prefs[Keys.ACTIVE_MODEL_ID] ?: SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN,
            speechLanguageCode = prefs[Keys.SPEECH_LANGUAGE_CODE] ?: SpeechLanguageCatalog.AUTO,
            triggerMode = prefs[Keys.TRIGGER_MODE]?.let { raw ->
                runCatching { DictationTriggerMode.valueOf(raw) }.getOrNull()
            } ?: DictationTriggerMode.TAP_TO_TOGGLE,
            defaultKeyboardView = prefs[Keys.DEFAULT_KEYBOARD_VIEW]?.let { raw ->
                runCatching { DefaultKeyboardView.valueOf(raw) }.getOrNull()
            } ?: DefaultKeyboardView.SMART_CONTEXT,
            floatingMicWidgetEnabled = prefs[Keys.FLOATING_MIC_WIDGET] ?: true,
            floatingMicOffsetXFraction = (prefs[Keys.FLOATING_MIC_OFFSET_X] ?: 0f).coerceIn(-1f, 1f),
            floatingMicOffsetYDp = (prefs[Keys.FLOATING_MIC_OFFSET_Y] ?: 0f).coerceIn(0f, 180f),
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            removeFillerWords = prefs[Keys.REMOVE_FILLER_WORDS] ?: true,
            autoProofreadWithAiCore = prefs[Keys.AUTO_PROOFREAD] ?: false,
            postProcessingStrictness = prefs[Keys.POST_PROCESSING_STRICTNESS]?.let { raw ->
                runCatching { PostProcessingStrictness.valueOf(raw) }.getOrNull()
            } ?: PostProcessingStrictness.STRICT,
            livePartialComposing = prefs[Keys.LIVE_PARTIAL_COMPOSING] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            autoSpaceAfterCommit = prefs[Keys.AUTO_SPACE] ?: true
        )
    }

    suspend fun setActiveModelId(modelId: String) {
        context.handyKeyDataStore.edit { it[Keys.ACTIVE_MODEL_ID] = modelId }
    }

    suspend fun setSpeechLanguageCode(code: String) {
        context.handyKeyDataStore.edit { it[Keys.SPEECH_LANGUAGE_CODE] = code }
    }

    suspend fun setTriggerMode(mode: DictationTriggerMode) {
        context.handyKeyDataStore.edit { it[Keys.TRIGGER_MODE] = mode.name }
    }

    suspend fun setDefaultKeyboardView(view: DefaultKeyboardView) {
        context.handyKeyDataStore.edit { it[Keys.DEFAULT_KEYBOARD_VIEW] = view.name }
    }

    suspend fun setFloatingMicWidgetEnabled(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.FLOATING_MIC_WIDGET] = enabled }
    }

    suspend fun setFloatingMicPosition(offsetXFraction: Float, offsetYDp: Float) {
        context.handyKeyDataStore.edit {
            it[Keys.FLOATING_MIC_OFFSET_X] = offsetXFraction.coerceIn(-1f, 1f)
            it[Keys.FLOATING_MIC_OFFSET_Y] = offsetYDp.coerceIn(0f, 180f)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.handyKeyDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setRemoveFillerWords(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.REMOVE_FILLER_WORDS] = enabled }
    }

    suspend fun setAutoProofreadWithAiCore(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.AUTO_PROOFREAD] = enabled }
    }

    suspend fun setPostProcessingStrictness(strictness: PostProcessingStrictness) {
        context.handyKeyDataStore.edit { it[Keys.POST_PROCESSING_STRICTNESS] = strictness.name }
    }

    suspend fun setLivePartialComposing(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.LIVE_PARTIAL_COMPOSING] = enabled }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setAutoSpaceAfterCommit(enabled: Boolean) {
        context.handyKeyDataStore.edit { it[Keys.AUTO_SPACE] = enabled }
    }
}
