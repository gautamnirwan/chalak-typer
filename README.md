# Chalak Typer — AI-Powered Android Keyboard

Chalak Typer is a production-structured AI Android Keyboard (`InputMethodService`) and Material 3 Jetpack Compose companion app powered by the **Google Gemini Interactions API**.

## Architecture

- **`ime/`**: System keyboard (`ChalakInputMethodService`), Liquid Glass Light/Dark palette (`ImePalette`), Canvas-rendered QWERTY/Numbers/Symbols keyboard (`ChalakKeyboardView`), layout definitions (`KeyboardLayoutModel`), key preview & alternate diacritic strip (`KeyPreviewPopup`), categorized emoji panel (`EmojiPickerView`), top AI toolbar with expandable preview/tone/reply/voice/translate cards (`AiToolbarView`), Android `SpeechRecognizer` coordinator (`VoiceInputController`), opt-in messaging screen reader (`ScreenContextAccessibilityService`, `ScreenChatExtractor`, `ScreenContextStore`) for WhatsApp/Instagram/Telegram/Messages Smart Replies, and atomic `InputConnection` text manipulation + password-field guard (`InputConnectionHelper`).
- **`ai/`**: `GeminiService` calling `POST https://generativelanguage.googleapis.com/v1/interactions` (`Api-Revision: 2026-05-20`, `store = false`) via OkHttp + Kotlinx Serialization, with `GeminiPrompts` and typed `GeminiResult` error handling. Defaults to `gemini-4-hydrogen` (`thinking_level: "low"`), substituting legacy/deprecated `gemini-2.5-flash`.
- **`data/`**: Jetpack DataStore Preferences (`SettingsRepository`) and `AppSettings` models storing the API key, model/latency preferences, target language, tone preservation, auto-translate toggle, custom tone prompts, appearance mode (Dark/Light/System), keyboard height, haptics, sound, and theme accent.
- **`ui/`**: Jetpack Compose Liquid Glass Material 3 companion app (`MainActivity`, `MainViewModel`, `GlassComponents`, `OnboardingScreen`, `CompanionSettingsScreen`, `TonePromptsScreen`) with floating pill navigation, live IME status detection, API key validation, custom tone prompt CRUD, and an interactive test playground.

## Building & Downloading to Your Phone

### Option A: Download Auto-Built APK from GitHub
1. Open the repository's **Releases** section (`latest`) or the latest run under **Actions → Build Chalak Typer APK**.
2. Download `ChalakTyper.apk` directly on your Android phone and tap it to install.

### Option B: Build Locally
1. Open `c:\antigravity\Chalak Typer` in Android Studio (Ladybug or newer) with Android SDK 35 installed, or configure `ANDROID_HOME` / `local.properties` (`sdk.dir=...`).
2. Run unit tests:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
3. Install on a device or emulator:
   ```powershell
   .\gradlew.bat installDebug
   ```
4. Launch **Chalak Typer**, follow the setup guide to enable and select **Chalak Typer AI Keyboard**, enable **Chalak Typer Chat Context Reader** (optional, for WhatsApp/Instagram/Telegram Smart Replies), and add your Gemini API key from Google AI Studio.
