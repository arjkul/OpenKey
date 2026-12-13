package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.DefaultKeyboardView
import com.example.data.model.DictationTriggerMode
import com.example.data.model.SpeechModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.handyKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "handykey_preferences"
)

data class KeyboardPreferences(
    val activeModelId: String = SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN,
    val triggerMode: DictationTriggerMode = DictationTriggerMode.TAP_TO_TOGGLE,
    val defaultKeyboardView: DefaultKeyboardView = DefaultKeyboardView.SMART_CONTEXT,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val removeFillerWords: Boolean = true,
    val autoProofreadWithAiCore: Boolean = false,
    val livePartialComposing: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val autoSpaceAfterCommit: Boolean = true
)

class KeyboardPreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
        val TRIGGER_MODE = stringPreferencesKey("trigger_mode")
        val DEFAULT_KEYBOARD_VIEW = stringPreferencesKey("default_keyboard_view")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val REMOVE_FILLER_WORDS = booleanPreferencesKey("remove_filler_words")
        val AUTO_PROOFREAD = booleanPreferencesKey("auto_proofread_aicore")
        val LIVE_PARTIAL_COMPOSING = booleanPreferencesKey("live_partial_composing")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val AUTO_SPACE = booleanPreferencesKey("auto_space_after_commit")
    }

    val preferencesFlow: Flow<KeyboardPreferences> = context.handyKeyDataStore.data.map { prefs ->
        KeyboardPreferences(
            activeModelId = prefs[Keys.ACTIVE_MODEL_ID] ?: SpeechModelCatalog.MODEL_AICORE_ADVANCED_EN,
            triggerMode = prefs[Keys.TRIGGER_MODE]?.let { raw ->
                runCatching { DictationTriggerMode.valueOf(raw) }.getOrNull()
            } ?: DictationTriggerMode.TAP_TO_TOGGLE,
            defaultKeyboardView = prefs[Keys.DEFAULT_KEYBOARD_VIEW]?.let { raw ->
                runCatching { DefaultKeyboardView.valueOf(raw) }.getOrNull()
            } ?: DefaultKeyboardView.SMART_CONTEXT,
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            removeFillerWords = prefs[Keys.REMOVE_FILLER_WORDS] ?: true,
            autoProofreadWithAiCore = prefs[Keys.AUTO_PROOFREAD] ?: false,
            livePartialComposing = prefs[Keys.LIVE_PARTIAL_COMPOSING] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            autoSpaceAfterCommit = prefs[Keys.AUTO_SPACE] ?: true
        )
    }

    suspend fun setActiveModelId(modelId: String) {
        context.handyKeyDataStore.edit { it[Keys.ACTIVE_MODEL_ID] = modelId }
    }

    suspend fun setTriggerMode(mode: DictationTriggerMode) {
        context.handyKeyDataStore.edit { it[Keys.TRIGGER_MODE] = mode.name }
    }

    suspend fun setDefaultKeyboardView(view: DefaultKeyboardView) {
        context.handyKeyDataStore.edit { it[Keys.DEFAULT_KEYBOARD_VIEW] = view.name }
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
