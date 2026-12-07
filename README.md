# Chalak Typer — AI-Powered Android Keyboard

Chalak Typer is an AI-powered Android keyboard (`InputMethodService`) and Material 3 Jetpack Compose companion app powered by the **Google Gemini Interactions API**.

> 📖 **New here?** Read **[HOW_TO_USE.md](./HOW_TO_USE.md)** for complete instructions on installation, setup, keyboard gestures, Gboard dictionary syncing, resizing, clipboard history, and the AI toolbar.

## Architecture

- **`ime/`**: Handles the system keyboard (`ChalakInputMethodService`), Liquid Glass Light/Dark palette (`ImePalette`), Canvas-rendered QWERTY, number, and symbol layouts (`ChalakKeyboardView`, `KeyboardLayoutModel`), key popups and alternate diacritics (`KeyPreviewPopup`), categorized emoji picker (`EmojiPickerView`), in-keyboard clipboard manager (`ClipboardPanelView`), live drag-and-drop resizing and positioning (`KeyboardResizeOverlay`, `KeyboardLayoutMath`), expandable top AI toolbar cards (`AiToolbarView`), Android `SpeechRecognizer` coordination (`VoiceInputController`), an optional `screenReader`-flavor accessibility reader (`ScreenContextAccessibilityService`, `AccessibilityChatTreeReader`, `ScreenChatExtractor`, `ScreenContextStore`), and atomic `InputConnection` updates with password-field protection (`InputConnectionHelper`).
- **`dictionary/`**: Provides the predictive word and next-word strip (`WordSuggestionEngine`, `WordRepository`), Android `UserDictionary` syncing (`SystemDictionaryReader`), Gboard `.zip`/`.txt` personal dictionary and shortcut imports (`GboardDictionaryParser`), and a conversational baseline vocabulary (`BaselineVocabulary`).
- **`clipboard/`**: Manages in-keyboard clipboard history (`ClipboardHistoryEngine`, `ClipboardHistoryManager`) with clip pinning, deletion, and password-field protection.
- **`ai/`**: Contains `GeminiService`, which calls `POST https://generativelanguage.googleapis.com/v1/interactions` (`Api-Revision: 2026-05-20`, `store = false`) using OkHttp and Kotlinx Serialization, alongside `GeminiPrompts` and typed `GeminiResult` error handling. It defaults to `gemini-4-hydrogen` (`thinking_level: "low"`), replacing the deprecated `gemini-2.5-flash`.
- **`data/`**: Manages Jetpack DataStore Preferences (`SettingsRepository`) and `AppSettings` models for the API key, model and thinking-level preferences, target language, tone preservation, auto-translate toggle, custom tone prompts, appearance mode (Dark, Light, or System), keyboard dimensions and position, haptics, sound, and theme accents.
- **`ui/`**: Implements the Material 3 Liquid Glass companion app (`MainActivity`, `MainViewModel`, `GlassComponents`, `OnboardingScreen`, `CompanionSettingsScreen`, `TonePromptsScreen`) with floating pill navigation, live IME status detection, API key validation, custom tone prompt management, and an interactive test playground.

## Building & Downloading to Your Phone

### Option A: Download Auto-Built APK from GitHub
1. Open the repository's **Releases** section (`latest`) or the most recent workflow run under **Actions → Build Chalak Typer APK**.
2. Download `ChalakTyper.apk` directly onto your Android phone and tap it to install (or choose `ChalakTyper-ScreenReader.apk` for optional ADB/Shizuku Accessibility Smart Reply support).
3. Read **[HOW_TO_USE.md](./HOW_TO_USE.md)** for full setup and usage instructions.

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
4. Launch **Chalak Typer**, follow the **Setup** tab to enable and select **Chalak Typer AI Keyboard**, and add your Gemini API key from **[Google AI Studio](https://aistudio.google.com/api-keys)**.
