package com.example

import com.example.speech.OnnxExternalDataInspector
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  private fun buildExternalLocationEntry(fileName: String): ByteArray {
    val nameBytes = fileName.toByteArray(Charsets.UTF_8)
    val out = ByteArrayOutputStream()
    // StringStringEntryProto: field 1 ("location"), field 2 (fileName)
    out.write(0x0a)
    out.write(0x08)
    out.write("location".toByteArray(Charsets.UTF_8))
    out.write(0x12)
    out.write(nameBytes.size)
    out.write(nameBytes)
    return out.toByteArray()
  }

  @Test
  fun detectsMissingAndPresentOnnxExternalDataFiles() {
    val tempDir = Files.createTempDirectory("onnx_ext_test").toFile()
    try {
      val encoderFile = File(tempDir, "encoder.onnx")
      val payload = ByteArrayOutputStream().apply {
        // Place across the 64 KB buffer boundary to test chunk overlap handling
        write(ByteArray(65_530) { 0x01 })
        write(buildExternalLocationEntry("encoder.onnx.data"))
        write(ByteArray(32) { 0x02 })
      }.toByteArray()
      encoderFile.writeBytes(payload)

      val refs = OnnxExternalDataInspector.extractExternalDataLocations(encoderFile)
      assertEquals(setOf("encoder.onnx.data"), refs)

      // Missing external data file should be flagged before native ORT init
      val missingBefore = OnnxExternalDataInspector.findMissingExternalDataFiles(tempDir)
      assertEquals(listOf("encoder.onnx.data"), missingBefore)

      // Once present and non-empty, validation passes
      File(tempDir, "encoder.onnx.data").writeBytes(byteArrayOf(1, 2, 3, 4))
      val missingAfter = OnnxExternalDataInspector.findMissingExternalDataFiles(tempDir)
      assertTrue(missingAfter.isEmpty())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun decodesAndResamplesStereo48kWavTo16kMono() {
    val sampleRate = 48_000
    val channels = 2
    val frames = 4800 // 0.1s at 48kHz -> 1600 samples at 16kHz
    val dataSize = frames * channels * 2
    val bb = java.nio.ByteBuffer.allocate(44 + dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    bb.put("RIFF".toByteArray(Charsets.US_ASCII))
    bb.putInt(36 + dataSize)
    bb.put("WAVE".toByteArray(Charsets.US_ASCII))
    bb.put("fmt ".toByteArray(Charsets.US_ASCII))
    bb.putInt(16)
    bb.putShort(1) // PCM
    bb.putShort(channels.toShort())
    bb.putInt(sampleRate)
    bb.putInt(sampleRate * channels * 2)
    bb.putShort((channels * 2).toShort())
    bb.putShort(16)
    bb.put("data".toByteArray(Charsets.US_ASCII))
    bb.putInt(dataSize)
    for (i in 0 until frames) {
      val s = (1000).toShort()
      bb.putShort(s)
      bb.putShort(s)
    }

    val decoded = com.example.speech.WavAudioLoader.readWavAs16kMono(bb.array().inputStream())
    assertEquals(1600, decoded.pcm16kMono.size)
    assertEquals(1000.toShort(), decoded.pcm16kMono[500])
    assertEquals(100L, decoded.durationMs)
  }

  @Test
  fun decisionModelRoutesMessageRepliesToVoiceMic() {
    val smsDecision = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
          android.text.InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND,
        packageName = "com.google.android.apps.messaging",
        hintText = "Text message"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.VOICE, smsDecision.panelMode)
    assertEquals(com.example.ime.InputContextCategory.MESSAGE_REPLY, smsDecision.category)

    val whatsappDecision = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
          android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NONE,
        packageName = "com.whatsapp",
        hintText = "Message"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.VOICE, whatsappDecision.panelMode)

    // Web chat reply inside Chrome still opens Voice Mic
    val webChatDecision = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
          android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND,
        packageName = "com.android.chrome",
        hintText = "Write a reply"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.VOICE, webChatDecision.panelMode)
  }

  @Test
  fun decisionModelRoutesAddressBarSearchAndPasswordsToQwerty() {
    val chromeAddressBar = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
          android.text.InputType.TYPE_TEXT_VARIATION_URI,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO,
        packageName = "com.android.chrome",
        hintText = "Search or type web address"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.QWERTY, chromeAddressBar.panelMode)
    assertEquals(com.example.ime.InputContextCategory.ADDRESS_BAR, chromeAddressBar.category)

    val searchBox = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH,
        packageName = "com.google.android.apps.messaging",
        hintText = "Search conversations"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.QWERTY, searchBox.panelMode)
    assertEquals(com.example.ime.InputContextCategory.SEARCH_BAR, searchBox.category)

    val genericSingleLine = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT,
        packageName = "com.example.forms",
        hintText = "First name"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.QWERTY, genericSingleLine.panelMode)

    // Password always stays QWERTY even in VOICE_FIRST mode
    val passwordField = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
          android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE,
        packageName = "com.example.app"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.VOICE_FIRST
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.QWERTY, passwordField.panelMode)
    assertEquals(com.example.ime.InputContextCategory.CREDENTIAL, passwordField.category)
  }

  @Test
  fun decisionModelRoutesCalculatorAndNumberInputsToNumericKeypad() {
    val calculatorApp = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_TEXT,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE,
        packageName = "com.google.android.calculator"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.NUMERIC, calculatorApp.panelMode)
    assertEquals(com.example.ime.NumericKeypadVariant.CALCULATOR, calculatorApp.numericVariant)
    assertEquals(com.example.ime.InputContextCategory.CALCULATOR, calculatorApp.category)

    val decimalNumber = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_NUMBER or
          android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or
          android.text.InputType.TYPE_NUMBER_FLAG_SIGNED,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE,
        packageName = "com.example.finance"
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.NUMERIC, decimalNumber.panelMode)
    assertEquals(com.example.ime.NumericKeypadVariant.CALCULATOR, decimalNumber.numericVariant)

    val phoneInput = com.example.ime.KeyboardContextDecisionModel.resolve(
      signals = com.example.ime.InputFieldSignals(
        inputType = android.text.InputType.TYPE_CLASS_PHONE,
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
      ),
      defaultPreference = com.example.data.model.DefaultKeyboardView.SMART_CONTEXT
    )
    assertEquals(com.example.data.model.KeyboardPanelMode.NUMERIC, phoneInput.panelMode)
    assertEquals(com.example.ime.NumericKeypadVariant.PHONE, phoneInput.numericVariant)
  }

  private fun synthesizeSwipeTrace(
    word: String,
    stepsPerSegment: Int = 8,
    jitterX: Float = 0f,
    jitterY: Float = 0f
  ): List<com.example.ime.SwipePoint> {
    val centers = com.example.ime.SwipeTypingDecoder.defaultQwertyCenters
    val keyPts = word.lowercase().map { centers.getValue(it) }
    val trace = ArrayList<com.example.ime.SwipePoint>()
    for (i in 0 until keyPts.size - 1) {
      val a = keyPts[i]
      val b = keyPts[i + 1]
      for (s in 0 until stepsPerSegment) {
        val t = s.toFloat() / stepsPerSegment.toFloat()
        val dx = if (s % 2 == 0) jitterX else -jitterX
        val dy = if (s % 2 == 0) jitterY else -jitterY
        trace.add(
          com.example.ime.SwipePoint(
            x = a.x + (b.x - a.x) * t + dx,
            y = a.y + (b.y - a.y) * t + dy
          )
        )
      }
    }
    trace.add(keyPts.last())
    return trace
  }

  @Test
  fun swipeTypingDecoderMatchesCommonWordsAndNoisyTraces() {
    val testWords = listOf("hello", "world", "the", "message", "keyboard", "thanks", "android", "quick")
    for (target in testWords) {
      val trace = synthesizeSwipeTrace(target, jitterX = 0.08f, jitterY = 0.06f)
      val decoded = com.example.ime.SwipeTypingDecoder.decode(trace, maxCandidates = 3)
      assertTrue("Expected '$target' in top swipe candidates, got $decoded", decoded.isNotEmpty())
      assertEquals("Top swipe match mismatch for '$target' (got $decoded)", target, decoded.first())
    }
  }

  @Test
  fun swipeTypingDecoderSupportsCustomDictionaryWordsAndShiftCasing() {
    val trace = synthesizeSwipeTrace("openkey")
    val decoded = com.example.ime.SwipeTypingDecoder.decode(
      rawPoints = trace,
      extraWords = listOf("openkey"),
      maxCandidates = 3
    )
    assertEquals("openkey", decoded.firstOrNull())

    assertEquals(
      "Hello",
      com.example.ime.SwipeTypingDecoder.applyShiftCasing("hello", com.example.ime.ShiftMode.SINGLE)
    )
    assertEquals(
      "HELLO",
      com.example.ime.SwipeTypingDecoder.applyShiftCasing("hello", com.example.ime.ShiftMode.CAPS_LOCK)
    )
    assertEquals(
      "hello",
      com.example.ime.SwipeTypingDecoder.applyShiftCasing("hello", com.example.ime.ShiftMode.OFF)
    )
  }

  @Test
  fun multilingualCatalogIncludesHindiAndResolvesLanguageOverrides() {
    val dolphin = com.example.data.model.SpeechModelCatalog.findById(
      com.example.data.model.SpeechModelCatalog.MODEL_HF_DOLPHIN_BASE_MULTI
    )
    assertEquals(com.example.data.model.SherpaModelArchitecture.DOLPHIN_CTC, dolphin.sherpaArchitecture)
    assertTrue(!dolphin.isEnglishOnlyModel())

    val whisperMulti = com.example.data.model.SpeechModelCatalog.findById(
      com.example.data.model.SpeechModelCatalog.MODEL_HF_WHISPER_BASE_MULTI
    )
    assertTrue(!whisperMulti.isEnglishOnlyModel())
    assertEquals("hi", whisperMulti.toLocale("hi").language)

    val whisperEn = com.example.data.model.SpeechModelCatalog.findById(
      com.example.data.model.SpeechModelCatalog.MODEL_HF_WHISPER_TINY_EN
    )
    assertTrue(whisperEn.isEnglishOnlyModel())

    val voskHindi = com.example.data.model.SpeechModelCatalog.findById(
      com.example.data.model.SpeechModelCatalog.MODEL_VOSK_HI
    )
    assertEquals("hi", voskHindi.shortLangCode())
    assertEquals("HI", com.example.data.model.SpeechLanguageCatalog.findByCode("hi-IN").shortLabel)
  }

  @Test
  fun minimalDiffPostProcessorAcceptsPunctuationAndMinorTypos() {
    val punctEval = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = "i think we should meet tomorrow at 3 pm",
      candidates = listOf("I think we should meet tomorrow at 3 PM."),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT
    )
    assertTrue(punctEval.acceptedAiEdit)
    assertTrue(!punctEval.wasGuardrailFallback)
    assertEquals("I think we should meet tomorrow at 3 PM.", punctEval.finalText)
    assertEquals(0, punctEval.wordEdits)

    val typoEval = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = "Please check the wether forecast before we leave for the airport",
      candidates = listOf("Please check the weather forecast before we leave for the airport."),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT
    )
    assertTrue(typoEval.acceptedAiEdit)
    assertEquals("Please check the weather forecast before we leave for the airport.", typoEval.finalText)
    assertEquals(1, typoEval.wordEdits)
  }

  @Test
  fun minimalDiffPostProcessorRejectsOverRewritingAndSelectsBestCandidate() {
    val source = "Can you send me the budget file before noon"
    // Candidate 0 paraphrases heavily; Candidate 1 only adds punctuation
    val eval = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = source,
      candidates = listOf(
        "Would you kindly forward the financial spreadsheet prior to midday?",
        "Can you send me the budget file before noon?"
      ),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT
    )
    assertTrue(eval.acceptedAiEdit)
    assertEquals("Can you send me the budget file before noon?", eval.finalText)

    // When all candidates hallucinate or add boilerplate, fall back to original source
    val fallbackEval = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = source,
      candidates = listOf(
        "Here is the corrected text: Could you please share the complete financial report?",
        "I would really appreciate it if you could send over the spreadsheet soon."
      ),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT
    )
    assertTrue(!fallbackEval.acceptedAiEdit)
    assertTrue(fallbackEval.wasGuardrailFallback)
    assertEquals(source, fallbackEval.finalText)
  }

  @Test
  fun minimalDiffPostProcessorProtectsNumbersDictionaryTermsAndUnsupportedScripts() {
    // Rejects altered numbers
    val numRejected = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = "The invoice total is 45 dollars for 3 seats",
      candidates = listOf("The invoice total is 55 dollars for 3 seats."),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT
    )
    assertTrue(numRejected.wasGuardrailFallback)
    assertEquals("The invoice total is 45 dollars for 3 seats", numRejected.finalText)

    // Preserves & restores exact casing of Personal Dictionary terms
    val dictEval = com.example.speech.MinimalDiffPostProcessor.selectBestMinimalCandidate(
      source = "openkey runs locally with ai core on pixel",
      candidates = listOf("openkey runs locally with ai core on Pixel."),
      strictness = com.example.data.model.PostProcessingStrictness.STRICT,
      protectedTerms = listOf("OpenKey", "AI Core")
    )
    assertTrue(dictEval.acceptedAiEdit)
    assertEquals("OpenKey runs locally with AI Core on Pixel.", dictEval.finalText)

    // Skips Hindi/Devanagari safely while supporting English & Spanish
    assertEquals(
      null,
      com.example.speech.MinimalDiffPostProcessor.resolveSupportedProofreaderLangCode(
        text = "नमस्ते आप कैसे हैं",
        speechLanguageCode = "auto"
      )
    )
    assertEquals(
      null,
      com.example.speech.MinimalDiffPostProcessor.resolveSupportedProofreaderLangCode(
        text = "hello",
        speechLanguageCode = "hi"
      )
    )
    assertEquals(
      "en",
      com.example.speech.MinimalDiffPostProcessor.resolveSupportedProofreaderLangCode(
        text = "hello world",
        speechLanguageCode = "auto"
      )
    )
    assertEquals(
      "es",
      com.example.speech.MinimalDiffPostProcessor.resolveSupportedProofreaderLangCode(
        text = "hola mundo",
        speechLanguageCode = "es-ES"
      )
    )
  }
}
