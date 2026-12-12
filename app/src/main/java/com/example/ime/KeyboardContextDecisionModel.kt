package com.example.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.example.data.model.DefaultKeyboardView
import com.example.data.model.KeyboardPanelMode
import java.util.Locale

enum class NumericKeypadVariant {
    CALCULATOR,
    PHONE,
    STANDARD
}

enum class InputContextCategory(val badgeLabel: String) {
    MESSAGE_REPLY("Message"),
    ADDRESS_BAR("Address Bar"),
    SEARCH_BAR("Search"),
    CALCULATOR("Calculator"),
    NUMERIC_INPUT("Numeric"),
    PHONE_NUMBER("Phone"),
    CREDENTIAL("Password"),
    STRUCTURED_TEXT("Text Field")
}

/**
 * Pure Kotlin snapshot of Android [EditorInfo] so the decision model is fast,
 * deterministic, and directly unit-testable on the JVM.
 */
data class InputFieldSignals(
    val inputType: Int = InputType.TYPE_NULL,
    val imeOptions: Int = EditorInfo.IME_ACTION_NONE,
    val packageName: String? = null,
    val hintText: String? = null,
    val fieldName: String? = null,
    val actionLabel: String? = null
) {
    companion object {
        fun fromEditorInfo(info: EditorInfo?): InputFieldSignals {
            if (info == null) return InputFieldSignals()
            return InputFieldSignals(
                inputType = info.inputType,
                imeOptions = info.imeOptions,
                packageName = info.packageName,
                hintText = info.hintText?.toString(),
                fieldName = info.fieldName,
                actionLabel = info.actionLabel?.toString()
            )
        }
    }
}

data class KeyboardContextDecision(
    val panelMode: KeyboardPanelMode,
    val numericVariant: NumericKeypadVariant,
    val category: InputContextCategory,
    val reason: String
)

/**
 * On-device, zero-permission decision model that classifies the active input box from
 * Android's [EditorInfo] signals:
 * - Calculator / numeric / phone / datetime fields -> [KeyboardPanelMode.NUMERIC]
 * - Browser address bars, search bars, passwords, emails, and short structured inputs -> [KeyboardPanelMode.QWERTY]
 * - Messaging / chat reply boxes and conversational compose fields -> [KeyboardPanelMode.VOICE]
 */
object KeyboardContextDecisionModel {

    private val CALCULATOR_PACKAGE_TOKENS = listOf(
        "calculator",
        "calc",
        "desmos",
        "photomath",
        "symbolab",
        "wolfram"
    )

    private val BROWSER_PACKAGE_TOKENS = listOf(
        "chrome",
        "firefox",
        "fenix",
        "mozilla",
        "brave",
        "opera",
        "duckduckgo",
        "emmx",
        "edge",
        "vivaldi",
        "sbrowser",
        "browser",
        "webview"
    )

    private val MESSAGING_PACKAGE_TOKENS = listOf(
        "messaging",
        "mms",
        "sms",
        "whatsapp",
        "telegram",
        "securesms",
        "signal",
        "facebook.orca",
        "messenger",
        "discord",
        "slack",
        "teams",
        "viber",
        "naver.line",
        "tencent.mm",
        "dynamite",
        "chat",
        "groupme",
        "skype",
        "imo.android"
    )

    private val ADDRESS_HINT_TOKENS = listOf(
        "web address",
        "address bar",
        "enter url",
        "type url",
        "website",
        "https://",
        "http://",
        "domain",
        "url"
    )

    private val SEARCH_HINT_TOKENS = listOf(
        "search",
        "find ",
        "filter",
        "lookup",
        "query"
    )

    private val CREDENTIAL_HINT_TOKENS = listOf(
        "password",
        "passcode",
        "passphrase",
        "username",
        "email",
        "e-mail",
        "sign in",
        "log in"
    )

    private val NUMERIC_HINT_TOKENS = listOf(
        "calculate",
        "expression",
        "enter amount",
        "amount",
        "price",
        "pin code",
        "enter pin",
        "verification code",
        "otp",
        "cvv",
        "zip code",
        "postal code",
        "phone number",
        "mobile number"
    )

    private val MESSAGE_HINT_TOKENS = listOf(
        "message",
        "reply",
        "chat",
        "text message",
        "write a comment",
        "add a comment",
        "comment",
        "say something",
        "send a ",
        "type here",
        "compose",
        "dictate",
        "scratchpad",
        "sms",
        "rcs",
        "dm "
    )

    fun resolve(
        info: EditorInfo?,
        defaultPreference: DefaultKeyboardView
    ): KeyboardContextDecision = resolve(InputFieldSignals.fromEditorInfo(info), defaultPreference)

    fun resolve(
        signals: InputFieldSignals,
        defaultPreference: DefaultKeyboardView
    ): KeyboardContextDecision {
        val inputClass = signals.inputType and InputType.TYPE_MASK_CLASS
        val variation = signals.inputType and InputType.TYPE_MASK_VARIATION
        val flags = signals.inputType and InputType.TYPE_MASK_FLAGS
        val imeAction = signals.imeOptions and EditorInfo.IME_MASK_ACTION

        val pkg = signals.packageName.orEmpty().lowercase(Locale.US)
        val hint = signals.hintText.orEmpty().lowercase(Locale.US)
        val field = signals.fieldName.orEmpty().lowercase(Locale.US)
        val actionLabel = signals.actionLabel.orEmpty().lowercase(Locale.US)
        val combinedTextHints = "$hint $field".trim()

        val isCalculatorApp = CALCULATOR_PACKAGE_TOKENS.any { pkg.contains(it) }
        val isBrowserApp = BROWSER_PACKAGE_TOKENS.any { pkg.contains(it) }
        val isMessagingApp = MESSAGING_PACKAGE_TOKENS.any { pkg.contains(it) }
        val isMultiLine = (flags and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0 ||
            (flags and InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE) != 0

        // 1. Numeric / Phone / Calculator / Datetime fields always open Numeric Keypad
        if (inputClass == InputType.TYPE_CLASS_PHONE) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.NUMERIC,
                numericVariant = NumericKeypadVariant.PHONE,
                category = InputContextCategory.PHONE_NUMBER,
                reason = "Phone number input"
            )
        }

        if (isCalculatorApp) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.NUMERIC,
                numericVariant = NumericKeypadVariant.CALCULATOR,
                category = InputContextCategory.CALCULATOR,
                reason = "Calculator app detected"
            )
        }

        if (inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_DATETIME) {
            val isCalcMath = (flags and InputType.TYPE_NUMBER_FLAG_DECIMAL) != 0 &&
                (flags and InputType.TYPE_NUMBER_FLAG_SIGNED) != 0
            val isPin = variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            val variant = when {
                isPin -> NumericKeypadVariant.STANDARD
                isCalcMath -> NumericKeypadVariant.CALCULATOR
                else -> NumericKeypadVariant.STANDARD
            }
            val category = if (isCalcMath) InputContextCategory.CALCULATOR else InputContextCategory.NUMERIC_INPUT
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.NUMERIC,
                numericVariant = variant,
                category = category,
                reason = if (isCalcMath) "Signed decimal numeric field" else "Numeric input field"
            )
        }

        if (combinedTextHints.isNotBlank() && NUMERIC_HINT_TOKENS.any { combinedTextHints.contains(it) }) {
            val variant = when {
                combinedTextHints.contains("phone") || combinedTextHints.contains("mobile") ->
                    NumericKeypadVariant.PHONE
                combinedTextHints.contains("calculate") || combinedTextHints.contains("expression") ->
                    NumericKeypadVariant.CALCULATOR
                else -> NumericKeypadVariant.STANDARD
            }
            val category = when (variant) {
                NumericKeypadVariant.CALCULATOR -> InputContextCategory.CALCULATOR
                NumericKeypadVariant.PHONE -> InputContextCategory.PHONE_NUMBER
                NumericKeypadVariant.STANDARD -> InputContextCategory.NUMERIC_INPUT
            }
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.NUMERIC,
                numericVariant = variant,
                category = category,
                reason = "Numeric field hint detected"
            )
        }

        // 2. Password & credential fields always open QWERTY for privacy & precision
        val isPassword = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        if (isPassword) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.QWERTY,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.CREDENTIAL,
                reason = "Password field"
            )
        }

        // 3. Respect explicit Always QWERTY or Always Voice overrides (after numeric & password safety checks)
        if (defaultPreference == DefaultKeyboardView.QWERTY_FIRST) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.QWERTY,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = classifyTextCategory(
                    variation = variation,
                    imeAction = imeAction,
                    isBrowserApp = isBrowserApp,
                    isMessagingApp = isMessagingApp,
                    isMultiLine = isMultiLine,
                    combinedTextHints = combinedTextHints,
                    actionLabel = actionLabel
                ),
                reason = "QWERTY-first preference"
            )
        }

        if (defaultPreference == DefaultKeyboardView.VOICE_FIRST) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.VOICE,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = classifyTextCategory(
                    variation = variation,
                    imeAction = imeAction,
                    isBrowserApp = isBrowserApp,
                    isMessagingApp = isMessagingApp,
                    isMultiLine = isMultiLine,
                    combinedTextHints = combinedTextHints,
                    actionLabel = actionLabel
                ),
                reason = "Voice-first preference"
            )
        }

        // 4. SMART_CONTEXT decision model:
        //    Only open the Mic deck when replying to messages / composing in a message box.
        //    Address bars, search boxes, emails, and structured text fields default to QWERTY.
        val isUriVariation = inputClass == InputType.TYPE_CLASS_TEXT &&
            variation == InputType.TYPE_TEXT_VARIATION_URI
        val isEmailVariation = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            )
        val isFilterOrStructuredVariation = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_FILTER ||
                variation == InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT
            )
        val hasAddressHint = ADDRESS_HINT_TOKENS.any { combinedTextHints.contains(it) }
        val hasSearchHint = SEARCH_HINT_TOKENS.any { combinedTextHints.contains(it) }
        val hasCredentialHint = CREDENTIAL_HINT_TOKENS.any { combinedTextHints.contains(it) }
        val hasMessageHint = MESSAGE_HINT_TOKENS.any { combinedTextHints.contains(it) }
        val hasSendAction = imeAction == EditorInfo.IME_ACTION_SEND ||
            actionLabel.contains("send") ||
            actionLabel.contains("reply") ||
            actionLabel.contains("post")

        // Explicit address bar / URL inputs -> QWERTY
        if (isUriVariation ||
            hasAddressHint ||
            imeAction == EditorInfo.IME_ACTION_GO ||
            (isBrowserApp && !isMultiLine && !hasSendAction && !hasMessageHint)
        ) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.QWERTY,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.ADDRESS_BAR,
                reason = "Address bar / URL input"
            )
        }

        // Explicit search inputs -> QWERTY
        if (imeAction == EditorInfo.IME_ACTION_SEARCH ||
            (hasSearchHint && !hasMessageHint && !hasSendAction) ||
            isFilterOrStructuredVariation
        ) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.QWERTY,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.SEARCH_BAR,
                reason = "Search or structured text field"
            )
        }

        // Email / login / username fields -> QWERTY
        if (isEmailVariation || (hasCredentialHint && !hasMessageHint)) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.QWERTY,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.STRUCTURED_TEXT,
                reason = "Email or account field"
            )
        }

        // Explicit messaging / reply / conversational compose signals -> VOICE (Mic button)
        val isMessageVariation = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE ||
                variation == InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE
            )
        val isMessagingReplyBox = isMessageVariation ||
            hasSendAction ||
            hasMessageHint ||
            (isMessagingApp && imeAction != EditorInfo.IME_ACTION_SEARCH) ||
            (isMultiLine && !isBrowserApp)

        if (isMessagingReplyBox) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.VOICE,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.MESSAGE_REPLY,
                reason = "Message or reply input box"
            )
        }

        // Browser web-chat multi-line compose with explicit message or multiline textarea -> VOICE
        if (isBrowserApp && isMultiLine) {
            return KeyboardContextDecision(
                panelMode = KeyboardPanelMode.VOICE,
                numericVariant = NumericKeypadVariant.STANDARD,
                category = InputContextCategory.MESSAGE_REPLY,
                reason = "Web message compose box"
            )
        }

        // Default fallback for generic single-line form boxes -> QWERTY
        return KeyboardContextDecision(
            panelMode = KeyboardPanelMode.QWERTY,
            numericVariant = NumericKeypadVariant.STANDARD,
            category = InputContextCategory.STRUCTURED_TEXT,
            reason = "Single-line text input"
        )
    }

    private fun classifyTextCategory(
        variation: Int,
        imeAction: Int,
        isBrowserApp: Boolean,
        isMessagingApp: Boolean,
        isMultiLine: Boolean,
        combinedTextHints: String,
        actionLabel: String
    ): InputContextCategory = when {
        variation == InputType.TYPE_TEXT_VARIATION_URI ||
            imeAction == EditorInfo.IME_ACTION_GO ||
            ADDRESS_HINT_TOKENS.any { combinedTextHints.contains(it) } -> InputContextCategory.ADDRESS_BAR
        imeAction == EditorInfo.IME_ACTION_SEARCH ||
            SEARCH_HINT_TOKENS.any { combinedTextHints.contains(it) } -> InputContextCategory.SEARCH_BAR
        variation == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE ||
            variation == InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE ||
            imeAction == EditorInfo.IME_ACTION_SEND ||
            actionLabel.contains("send") ||
            actionLabel.contains("reply") ||
            MESSAGE_HINT_TOKENS.any { combinedTextHints.contains(it) } ||
            isMessagingApp ||
            (isMultiLine && !isBrowserApp) -> InputContextCategory.MESSAGE_REPLY
        else -> InputContextCategory.STRUCTURED_TEXT
    }
}
