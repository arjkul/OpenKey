<h1 align="center">OpenKey</h1>

<p align="center">
  <b>A voice-first Android keyboard that transcribes your speech with local models, on your phone.</b><br>
  Whisper · Cohere Transcribe · NVIDIA Parakeet · Moonshine · SenseVoice · Vosk · Google AI Core
</p>

<p align="center">
  <a href="https://github.com/arjkul/OpenKey/releases/latest/download/OpenKey-debug.apk">
    <img src="https://img.shields.io/badge/Download-OpenKey%20APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Download OpenKey APK">
  </a>
  &nbsp;
  <a href="https://github.com/arjkul/OpenKey/releases">
    <img src="https://img.shields.io/badge/GitHub-Releases-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Releases">
  </a>
</p>

<p align="center">
  <img src="docs/openkey-demo.gif" width="300" alt="OpenKey demo: choosing a local speech model, the mic opening automatically in a message box, on-device transcription with Cohere Transcribe, and the Smart Auto keyboard setting">
</p>

---

## Why OpenKey?

On the desktop, [Handy](https://github.com/cjpais/Handy) made local, open-source speech-to-text easy: press a key, talk, and the text lands in whatever box you're in. Android had nothing like it. The free default keyboard opens to QWERTY every time, and you can't choose which speech model does the listening.

OpenKey brings that idea to Android as a real system keyboard (an IME):

- **Your choice of model.** Download Whisper, Cohere Transcribe, Parakeet and others from Hugging Face, or use what's already on the phone.
- **Runs on the device.** Recognition and cleanup happen on your phone. The network is used only to download models.
- **The keyboard opens in the right mode.** A small decision model picks voice, QWERTY or a number pad based on the field you tapped.

## Design decisions

**No accuracy line drawn for the user.** Whisper Tiny is about 100 MB. Cohere Transcribe is about 2.7 GB and far more accurate. Both ship in the app, along with Parakeet, Moonshine, SenseVoice, and Vosk, and any Sherpa-ONNX model can be imported from Hugging Face. How you use the keyboard decides which model you download. Honest note: Sherpa-ONNX was a lazy call. It was the first thing the AI suggested, and I went with it.

**The keyboard opens in the right mode — and floats like Wispr Flow for voice.** A small decision model reads the field type Android reports and picks the surface: voice in a message box, QWERTY in an address bar or search field, number pad for phone and PIN fields. In voice mode, OpenKey renders as a compact, draggable floating mic pill inside a transparent, touch-through IME window (`onComputeInsets` + `TOUCHABLE_INSETS_REGION`), so the underlying app stays full-screen and interactive without needing Accessibility Services or overlay permissions. Tap to speak and insert directly into the focused text box, drag to reposition, or tap the keyboard icon to expand QWERTY.

**QWERTY still has to feel like a real keyboard.** Even on a voice-first IME, you fall back to typing every day. Swipe-to-type runs locally in plain Kotlin against a built-in English lexicon plus your personal dictionary, with a live trail and tappable word suggestions. The action key shows **Enter** instead of **Done**, holding Backspace keeps deleting continuously until you lift your finger, and long-pressing the spacebar pops open Android's keyboard switcher menu.

**Google AI Core stays — with Handy-style minimal-diff post-processing.** Everything else is local and your choice. AI Core is Google's and fixed, and its proofreading and tone features will not work on non-Pixel phones. When AI Core Post-Processing is enabled, OpenKey runs each transcript through Gemini Nano Proofreader (`InputType.VOICE`) behind a strict minimal-diff guardrail (`MinimalDiffPostProcessor`): punctuation, casing, and obvious speech typos get cleaned up, while your wording, numbers, and Personal Dictionary terms stay intact. If AI Core ever edits too broadly—or you're dictating in an unsupported script like Hindi—it falls back to the faithful original, and you can revert to the raw transcript in one tap.

**Built fast, on purpose.** OpenKey was a real test of Gemini Neon. It almost one-shotted the app: a couple of hours from start to a working keyboard in daily use. The Android simulator cannot use the desktop microphone, so model testing ran through WAV file playback in the simulator. Expect rough edges. Bug reports and pull requests are welcome.

## Features

- 🎙️ **Voice-first keyboard.** Use tap-to-toggle, or hold-to-talk with a hands-free lock. Words can stream into the field as you speak.
- 🧠 **Smart Auto keyboard surface.** The mic opens in chat and reply boxes, QWERTY in address bars, search, email and password fields, and a number pad for calculators, PINs and phone numbers. You can also set the keyboard to always open on voice or always on QWERTY.
- 📦 **Model manager.** Download, switch and delete models in the app, or import any Sherpa-ONNX model repo from Hugging Face (`owner/repo`).
- ✨ **Handy-style on-device post-processing (optional).** Local filler-word removal plus minimal-diff Google AI Core (Gemini Nano) post-processing with *Minimal* / *Light Polish* strictness guardrails, 1-tap **Raw** revert right after dictating, and optional tone rewrites.
- 🗂️ **Vault.** Your transcription history is stored locally and can be searched. You can also add a personal dictionary for names and jargon, and voice snippets such as *"my email"*.
- 🧪 **Studio scratchpad.** Test any model with a sample clip, a TTS voice or your own `.wav` file. You can also see which keyboard the decision model would pick for a message box, an address bar, a calculator or a search box.

## Supported models

| Model | Engine | Languages | Approx. size |
|---|---|---|---|
| OpenAI Whisper Tiny EN (int8) | Sherpa-ONNX | English | ~42 MB |
| Dolphin Base CTC Multi-Lang (int8) | Sherpa-ONNX | 40 Indic & Asian langs (incl. Hindi, Tamil, Telugu, Marathi, Bengali, Gujarati, Punjabi) | ~190 MB |
| OpenAI Whisper Tiny / Base / Small Multilingual (int8) | Sherpa-ONNX | 99 languages (incl. Hindi & Hinglish) | ~105–360 MB |
| Moonshine Tiny EN (int8) | Sherpa-ONNX | English | ~50 MB |
| SenseVoice Small (int8) | Sherpa-ONNX | EN, ZH, JA, KO, Cantonese | ~230 MB |
| NVIDIA Parakeet TDT 0.6B v3 (int8) | Sherpa-ONNX | 25 European languages | ~640 MB |
| Cohere Transcribe 14-Lang (int8) | Sherpa-ONNX | 14 languages | ~1.65 GB |
| Vosk Compact | Vosk | EN-US, EN-IN, HI, GU, TE, ES, FR, DE, ZH, JA, KO, PT | 31–100 MB each |
| Google AI Core Speech (Advanced / Basic) | ML Kit GenAI | English (US) | System-managed |
| Android on-device recognizer | Android | System default | Built in (fallback) |

Any other Sherpa-ONNX export on Hugging Face can be added with **Models → Import HF Repo**. Each model has its own license, so check its model card before you redistribute it.

## How Smart Auto decides

The keyboard reads only the standard metadata Android gives every keyboard about the focused field (`EditorInfo`): the input type, the IME action, the hint text, the field name and the app's package name. It doesn't use an Accessibility Service, and it doesn't read the screen.

| Field | Opens |
|---|---|
| Phone number, number, date, or calculator app | Number pad |
| Password | QWERTY (always, whatever your settings) |
| URL / address bar, search box, email or login | QWERTY |
| Message, reply, comment, multi-line compose, or a field with a **Send** action | 🎙️ Voice |
| Anything else | QWERTY |

The logic lives in [`KeyboardContextDecisionModel.kt`](app/src/main/java/com/example/ime/KeyboardContextDecisionModel.kt) and is plain Kotlin, so it's easy to tweak.

## Install

1. **Get the APK.** [**Download OpenKey-debug.apk (latest)**](https://github.com/arjkul/OpenKey/releases/latest/download/OpenKey-debug.apk) — or download the prebuilt [`OpenKey-debug.apk`](https://github.com/arjkul/OpenKey/raw/main/OpenKey-debug.apk) directly from this repo, browse [all Releases](https://github.com/arjkul/OpenKey/releases), or build it yourself below.
   - *Updating from an older test build (e.g. via Obtainium)?* If Android shows **Signing certificate mismatch** or `failureConflict`, uninstall the old build once and reinstall this APK. Releases now use a single persistent signing key, so every update after that installs in place without uninstalling.
2. **Open the app.** The *Keyboard Readiness* card walks you through three steps:
   - grant microphone access
   - enable **OpenKey Voice Keyboard** in system keyboard settings
   - switch your active keyboard to it
3. **Choose a model.** Go to **Models** and download one. *Whisper Tiny EN* is a quick first test; *Dolphin Base CTC* and *Whisper Multilingual* add Hindi & Indic languages; *Cohere Transcribe* and *Parakeet* are more accurate but much larger.
4. **Try it out.** Tap any message box and talk using the floating mic pill.

**Requirements:** Android 8.0+ (API 26). The Google AI Core features need a phone that supports Gemini Nano; everything else runs on any phone with enough storage and RAM for the model you choose.

## Build from source

You'll need Android Studio (recent enough for AGP 9) and JDK 17+.

```bash
git clone https://github.com/arjkul/OpenKey.git
cd OpenKey

# Decode the shared debug keystore so local builds match GitHub Release updates:
base64 -d debug.keystore.base64 > debug.keystore

./gradlew assembleDebug
adb install -r OpenKey-debug.apk
```

The build needs no API keys or secrets. The first build downloads the sherpa-onnx Android library from Hugging Face. Release builds read `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` from the environment.

## Known issues

- **Screen recorders can take the mic.** If a screen recorder is capturing microphone audio, the keyboard may get only silence and show *"No microphone signal received"*. To record a demo, set the recorder's audio to *None* or *Device audio*.
- **Big models need patience.** Cohere Transcribe is about 2.7 GB. The first load and the first transcription take a while on mid-range phones.
- **Vibe-coded.** This app was built largely with AI coding tools. It works on my phone, but expect rough edges. Bug reports and PRs are very welcome.

## Privacy

- Audio is processed on the device. Nothing is uploaded, and there's no account or analytics.
- Internet access is used only to download models (and the optional sample clip) from Hugging Face and Alpha Cephei.
- Your transcription history and dictionary are stored in a local database on the phone.

## Credits

- [Handy](https://github.com/cjpais/Handy) by CJ Pais inspired this project.
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (k2-fsa) provides the on-device runtime, and [csukuangfj](https://huggingface.co/csukuangfj) on Hugging Face provides the model exports.
- [Vosk](https://alphacephei.com/vosk/) (Alpha Cephei) provides the compact streaming models.
- Google ML Kit GenAI (AI Core) provides on-device speech, proofreading and rewriting.
- The model families come from OpenAI (Whisper), Cohere, NVIDIA (Parakeet), Moonshine and SenseVoice.

## License

[MIT](LICENSE)
