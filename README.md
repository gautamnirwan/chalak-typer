# Chalak Typer — AI-Powered Android Keyboard

Chalak Typer is a production-structured AI Android Keyboard (`InputMethodService`) and Material 3 Jetpack Compose companion app powered by the **Google Gemini Interactions API**.

> 📖 **New here?** Read **[HOW_TO_USE.md](./HOW_TO_USE.md)** for complete installation, setup, keyboard gesture, Gboard dictionary sync, resize, clipboard, and AI toolbar instructions.

## Architecture

- **`ime/`**: System keyboard (`ChalakInputMethodService`), Liquid Glass Light/Dark palette (`ImePalette`), Canvas-rendered QWERTY/Numbers/Symbols keyboard (`ChalakKeyboardView`), layout definitions (`KeyboardLayoutModel`), key preview & alternate diacritic strip (`KeyPreviewPopup`), categorized emoji panel (`EmojiPickerView`), in-keyboard clipboard panel (`ClipboardPanelView`), live drag resize/position overlay & math (`KeyboardResizeOverlay`, `KeyboardLayoutMath`), top AI toolbar with expandable preview/tone/reply/voice/translate/resize cards (`AiToolbarView`), Android `SpeechRecognizer` coordinator (`VoiceInputController`), optional `screenReader`-flavor accessibility reader (`ScreenContextAccessibilityService`, `AccessibilityChatTreeReader`, `ScreenChatExtractor`, `ScreenContextStore`), and atomic `InputConnection` text manipulation + password-field guard (`InputConnectionHelper`).
- **`dictionary/`**: Predictive word & next-word strip (`WordSuggestionEngine`, `WordRepository`), Android system `UserDictionary` sync (`SystemDictionaryReader`), Gboard `.zip`/`.txt` personal dictionary & shortcut importer (`GboardDictionaryParser`), and conversational baseline vocabulary (`BaselineVocabulary`).
- **`clipboard/`**: In-keyboard clipboard history manager (`ClipboardHistoryEngine`, `ClipboardHistoryManager`) with pinning, deletion, and password-field protection.
- **`ai/`**: `GeminiService` calling `POST https://generativelanguage.googleapis.com/v1/interactions` (`Api-Revision: 2026-05-20`, `store = false`) via OkHttp + Kotlinx Serialization, with `GeminiPrompts` and typed `GeminiResult` error handling. Defaults to `gemini-4-hydrogen` (`thinking_level: "low"`), substituting legacy/deprecated `gemini-2.5-flash`.
- **`data/`**: Jetpack DataStore Preferences (`SettingsRepository`) and `AppSettings` models storing the API key, model/latency preferences, target language, tone preservation, auto-translate toggle, custom tone prompts, appearance mode (Dark/Light/System), keyboard height, haptics, sound, and theme accent.
- **`ui/`**: Jetpack Compose Liquid Glass Material 3 companion app (`MainActivity`, `MainViewModel`, `GlassComponents`, `OnboardingScreen`, `CompanionSettingsScreen`, `TonePromptsScreen`) with floating pill navigation, live IME status detection, API key validation, custom tone prompt CRUD, and an interactive test playground.

## Building & Downloading to Your Phone

### Option A: Download Auto-Built APK from GitHub
1. Open the repository's **Releases** section (`latest`) or the latest run under **Actions → Build Chalak Typer APK**.
2. Download `ChalakTyper.apk` directly on your Android phone and tap it to install (or `ChalakTyper-ScreenReader.apk` for optional ADB/Shizuku Accessibility Smart Reply support).
3. See **[HOW_TO_USE.md](./HOW_TO_USE.md)** for full setup & usage instructions.

### Option B: Build Locally
1. Clone this repository and open the project folder in Android Studio (Ladybug or newer) with Android SDK 35 installed, or configure `ANDROID_HOME` / `local.properties` (`sdk.dir=...`).
2. Run unit tests:
   ```powershell
   .\gradlew.bat testStandardDebugUnitTest testScreenReaderDebugUnitTest
   ```
3. Install the standard build on a device or emulator:
   ```powershell
   .\gradlew.bat installStandardDebug
   ```
4. Launch **Chalak Typer**, follow the **Setup** tab to enable and select **Chalak Typer AI Keyboard**, and add your Gemini API key from Google AI Studio.
