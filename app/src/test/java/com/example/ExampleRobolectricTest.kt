package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DictionaryRuleEntity
import com.example.data.model.DictionaryRuleType
import com.example.speech.LocalTranscriptPolishPipeline
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("HandyKey", appName)
    }

    @Test
    fun `local polish removes filler words stutters and applies dictionary rules`() {
        val raw = "um hello hello handy key uh please send my email"
        val cleaned = LocalTranscriptPolishPipeline.cleanSpeechDisfluencies(raw)
        val rules = listOf(
            DictionaryRuleEntity(
                spokenTrigger = "handy key",
                replacementText = "HandyKey",
                ruleType = DictionaryRuleType.WORD_CORRECTION.name
            ),
            DictionaryRuleEntity(
                spokenTrigger = "my email",
                replacementText = "alex@example.com",
                ruleType = DictionaryRuleType.VOICE_SNIPPET.name
            )
        )
        val replaced = LocalTranscriptPolishPipeline.applyDictionaryRules(cleaned, rules)
        val normalized = LocalTranscriptPolishPipeline.normalizeCasingAndPunctuation(replaced)
        assertEquals("Hello HandyKey please send alex@example.com", normalized)
    }
}
