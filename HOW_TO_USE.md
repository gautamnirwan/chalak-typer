# How to Use Chalak Typer (Complete User Guide)

**Chalak Typer** (`v1.4.0`) is an Android AI keyboard and companion app (Android 8.0+ / API 26+) powered directly by your own **Google Gemini API key** via the Gemini Interactions API (`store = false`).

---

## Table of Contents
1. [Which APK Should You Download?](#1-which-apk-should-you-download)
2. [Installation on Android](#2-installation-on-android)
3. [First-Time Setup (3 Steps)](#3-first-time-setup-3-steps)
4. [Keyboard Typing & Gestures](#4-keyboard-typing--gestures)
5. [AI Toolbar Features](#5-ai-toolbar-features)
6. [Predictive Word Suggestions & Gboard Dictionary Sync](#6-predictive-word-suggestions--gboard-dictionary-sync)
7. [Clipboard History Manager](#7-clipboard-history-manager)
8. [Resize, One-Handed Mode & Floating Position](#8-resize-one-handed-mode--floating-position)
9. [Companion App Settings & Custom Tones](#9-companion-app-settings--custom-tones)
10. [Privacy & Protected Fields](#10-privacy--protected-fields)
11. [Troubleshooting](#11-troubleshooting)

---

## 1. Which APK Should You Download?

Open the [Latest Release](https://github.com/gautamnirwan/chalak-typer/releases/tag/latest):

| File | Recommended For | How **Smart Reply** Works |
| :--- | :--- | :--- |
| **`ChalakTyper.apk`** *(Recommended)* | Nearly everyone — normal installation via browser or file manager | Reads the message you **copied to the clipboard** |
| **`ChalakTyper-ScreenReader.apk`** | Power users who install via **ADB / Shizuku** | Adds Android `ScreenContextAccessibilityService` to read visible chat threads automatically (with clipboard fallback) |

> **Why two APKs?** On modern Android versions, Google Play Protect's *Enhanced Fraud Protection* automatically blocks apps sideloaded from browsers, WhatsApp, or file managers if they declare `BIND_ACCESSIBILITY_SERVICE`. Keeping `ChalakTyper.apk` free of Accessibility permissions prevents that automatic block.

---

## 2. Installation on Android

1. On your phone, download [`ChalakTyper.apk`](https://github.com/gautamnirwan/chalak-typer/releases/download/latest/ChalakTyper.apk) from GitHub Releases.
2. Tap the downloaded `.apk` file in your browser or Files app.
3. If Android asks for permission to install from that app, enable **Allow from this source** and go back.
4. **If Google Play Protect warns *"Play Protect doesn't recognize this app's developer"*** (normal for self-signed APKs distributed outside the Google Play Store):
   - Tap **More details** → **Install anyway**.
5. **If you see *"App not installed"***:
   - Uninstall any older build signed with a different key first, then install `ChalakTyper.apk` again.

---

## 3. First-Time Setup (3 Steps)

Open the **Chalak Typer** companion app on the **Setup** tab:

### Step 1 — Enable in Settings
1. Tap **Open Keyboard Settings** on the **1. Enable in Settings** card.
2. Turn **ON** **Chalak Typer AI Keyboard**.
3. Confirm Android's standard third-party keyboard prompt.

### Step 2 — Switch Keyboard
1. Return to Chalak Typer and tap **Choose Input Method** on the **2. Switch Keyboard** card.
2. Select **Chalak Typer AI Keyboard**.
   - *(At any time later while typing, you can also switch keyboards using Android's small keyboard icon in the bottom navigation bar.)*

### Step 3 — Get & Add Your Gemini API Key

#### Where to get a free Gemini API key
1. Open **[Google AI Studio — API Keys](https://aistudio.google.com/api-keys)** in your browser and sign in with your Google account.
2. Accept the Terms of Service if prompted:
   - **First-time users**: Google AI Studio automatically creates a default Google Cloud project and API key for you — click the key row and tap **Copy key**.
   - **Returning / Google Cloud users**: Click **Create API key** and choose a project. *(If no projects show up, open **Dashboard → Projects → Import projects** in Google AI Studio first to import your Google Cloud project.)*
3. Copy the generated key (keys start with **`AQ...`** for modern Google AI Studio authorization keys, or **`AIzaSy...`** for API-restricted standard keys).
   - **Important**: The Gemini API rejects **unrestricted** standard keys (`AIzaSy...` without API restrictions). Creating a new key in Google AI Studio (`AQ...`) avoids this automatically.
   - The default **Gemini 4 Hydrogen** model works on Google AI Studio's free tier, whereas **Gemini 4 Neon** is not available on the free tier and requires billing enabled via **Set up billing** on the API Keys page.

#### Add the key in Chalak Typer
1. In Chalak Typer, tap **Add API Key** on the **Setup** tab (or switch to the **Settings** tab at the bottom).
2. Paste your copied key into **API Key (DataStore Preferences)**.
   - Tap the eye icon if you want to inspect the pasted characters.
3. Tap **Validate Key**.
   - You should see `Key verified • <latency>ms` and **Connected** in the top-right badge.

### Optional Permissions & Setup Playground
- **Microphone (for AI Voice Typing)**: On the **Setup** tab, tap **Allow Mic** and grant audio recording permission.
- **Chat Screen Reader** *(only visible in `ChalakTyper-ScreenReader.apk`)*: Tap **Enable Chat Reader**, then turn on **Chalak Typer Chat Context Reader** in Android's Accessibility settings.
- **Test Keyboard Here** *(bottom of the Setup tab)*:
  - Tap **Load typo draft**, tap inside the text field, then tap **Fix** or **Tone** on the keyboard toolbar.
  - Tap **Copy message for Reply**, tap the text field to open the keyboard, and then tap **Reply** on the toolbar to preview Smart Reply.

---

## 4. Keyboard Typing & Gestures

### Switching Keyboard Layouts
- **`?123`**: Switch to **Symbols 1** (top number row + `@ # $ _ & - + ( ) / * " ' : ; ! ?`).
- **`=\<`** *(from Symbols 1)*: Switch to **Symbols 2** (`₹ £ € ¥ ~ | √ π ÷ × % © ® ™ ✓ [ ] < >`).
- **`ABC`**: Return to letters.
- **Emoji key** *(bottom-row smiley icon)*: Opens the emoji picker with **🕒 Recent**, **😀 Smileys**, **👋 Gestures**, **❤️ Hearts**, **🚀 Objects**, and **☑️ Symbols**, plus **ABC** and repeat-to-delete **Backspace**.

### Typing Shortcuts & Gestures
- **Shift / Caps Lock**:
  - **Single tap**: Capitalizes the next letter.
  - **Double-tap** or **long-press Shift**: Locks **Caps Lock** on. Tap again to turn it off.
- **Long-press Character Alternates**: Press and hold a key, then slide to pick an alternate character:
  - **`q`–`p`**: Digits `1`–`0` (plus accents on `e`, `y`, `u`, `i`, `o`).
  - **Letters**: Accents on `a`, `s`, `c`, `n` and quick symbols (`@ # $ _ & - + ( ) * " ' : ; ! ?`).
  - **`.` (Period)**: `, ! ? : ; @ # … /`
  - **`,` (Comma)**: `' " ( ) -`
  - **`$` (in `?123` Symbols)**: `₹ € £ ¥`
- **Spacebar Cursor Sliding**: Touch and drag left/right on the Spacebar (`◀ Move Cursor ▶`) to move the text cursor one character at a time without tapping inside the text box.
- **Smart Backspace**:
  - **Tap** to delete one character.
  - **Press and hold** to delete continuously; after 16 ticks, it speeds up to delete whole words at a time, and stops vibrating immediately once the field is empty or you lift your finger.
- **Dedicated Number Row**: The `1`–`0` number row stays pinned above the QWERTY keys by default (this can be toggled off under **Settings → Dedicated Number Row**).

---

## 5. AI Toolbar Features

The scrollable **Top AI Toolbar** sits at the top of the keyboard deck. Unless you have selected specific text, **Fix**, **Tone**, and **Translate** automatically act on the text inside the current input field (up to 2,500 characters before the cursor and 1,500 after).

### ✨ Fix (Grammar & Spelling)
1. Type your draft (or select a sentence).
2. Tap **Fix**.
3. Review the corrected text in the **Preview Banner**:
   - **Replace**: Replaces your text/selection with the fix.
   - **Retry** *(circular arrow)*: Generates another suggestion.
   - **Cancel**: Keeps your original text.
4. After you tap **Replace**, an **Undo** chip appears on the toolbar in case you want to revert to your original text.

### Tone (Rewrite Style & Custom Prompts)
1. Tap **Tone** on the toolbar.
2. Pick a built-in tone pill or any custom prompt you have created:
   - Built-in: **💼 Professional**, **😎 Casual**, **🤝 Polite**, **✂️ Shorten**, **😄 Funny**, **🙃 Sarcastic**
3. Review the preview banner and tap **Replace** (or **Retry** / **Cancel**).

### Reply (Smart Reply — Positive / Neutral / Negative)
- **Standard APK (`ChalakTyper.apk`)**:
  1. Copy the incoming message from WhatsApp/SMS/email/chat.
  2. Tap the reply text box and tap **Reply** on the keyboard toolbar.
  3. Tap one of the 3 generated replies (**Positive**, **Neutral**, **Negative**) to insert it.
- **ScreenReader APK (`ChalakTyper-ScreenReader.apk`)**:
  - With **Chalak Typer Chat Context Reader** enabled, tap **Reply** directly inside supported chat apps to read recent visible lines automatically (it falls back to the clipboard if no on-screen messages are captured).

### Translate (+ Auto-Translate on Send)
- **Single tap on `Translate`**: Opens the translation panel (`EN → <Target Language>`):
  - Pick from **16 languages**: Spanish, French, German, Hindi, Hinglish, Japanese, Korean, Chinese (Simplified), Portuguese, Italian, Arabic, Russian, Dutch, Turkish, Indonesian, and English.
  - Tap **Translate Draft** to preview the translation, then tap **Replace**.
- **Long-press on `Translate`**: Translates your current draft immediately without opening the language selector panel.
- **Auto-Translate on Send (`Auto: ON`)**:
  1. Turn **Auto: ON** in the Translate bar (or enable **Auto-Translate on Send** in **Settings**).
  2. The toolbar chip updates to **`Auto · <CODE>`** (for example, `Auto · ES`), and the spacebar shows `🌐 Auto • <Language>`.
  3. Write your message and tap the keyboard's **Send**, **Search**, **Go**, **Next**, or **Done** action key; Chalak Typer translates the draft into your target language first and then submits it. *(Pressing standard `Enter ↵` in a plain multiline box adds a newline instead of auto-sending.)*

### 🎤 AI Voice Typing (Right Circular Mic Button)
1. Make sure **Allow Mic** was granted in **Setup**.
2. Tap the circular **Mic** icon at the top-right of the toolbar.
3. Speak naturally; your live transcript appears inside the **AI Voice Typing** card.
4. When you finish speaking (or tap **Insert**), Chalak Typer sends the speech to Gemini to remove filler words and add proper punctuation, then inserts the cleaned text.
   - *Safety fallback*: If your network or API key fails, your **raw speech transcript** is still inserted so your dictated words are never lost.
   - Tap **Cancel** anytime to discard.

---

## 6. Predictive Word Suggestions & Gboard Dictionary Sync

When **Predictive Word Strip** is enabled in **Settings**, up to **3 suggestion pills** appear right above the keyboard keys. Tap any pill to complete the current word (or insert a predicted next word), followed by a trailing space.

Android blocks third-party keyboards from directly reading Gboard's private auto-learned cache, so Chalak Typer combines multiple sources automatically:

1. **On-Device Word & Next-Word History (`Learn On-Device Word History`)**:
   - Learns words (2–32 characters) and 2-word pairs locally on your phone after you press the spacebar, enter punctuation, or tap a suggestion.
   - Automatically **skips** passwords, OTPs or digit-heavy strings (> 2 digits), URLs (`://`), emails (`@`), and API keys (`AQ.`, `AIza`).
2. **Android Personal Dictionary (`Sync Android User Dictionary`)**:
   - Automatically syncs words and shortcuts stored in Android's system User Dictionary (you can also tap **Sync System Dict** in Settings to refresh it at any time).
3. **Import Your Gboard Personal Dictionary (`.zip` or `.txt`)**:
   - On your phone, open **Gboard → Settings → Dictionary → Personal dictionary → Export** (exports a `.zip` file).
   - Open **Chalak Typer → Settings → Word Suggestions & Dictionary Sync**.
   - Tap **Import** beside **Import Gboard Dictionary** and select your exported `.zip` (or `.txt`/`.tsv`) file.
   - **Shortcuts**: Any Gboard text shortcuts (e.g., `omw` → `On my way!`) appear with a **`⚡`** badge on the suggestion strip when you type the shortcut.
4. **English & Hinglish Baseline Vocabulary**: Includes built-in everyday conversational starters and common words.

You can clear your learned history or imported Gboard entries at any time using **Clear History** or **Clear Gboard Import** in Settings.

---

## 7. Clipboard History Manager

Tap the pinned **Clipboard icon** (next to the Mic icon on the top-right of the toolbar) to open the in-keyboard **Clipboard** panel:

- **Paste**: Tap any saved clip card to insert it at the cursor (`Undo` appears if you want to revert).
- **Pin (`📌`)**: Keep important snippets (addresses, links, templates) pinned at the top. Stores up to **25 pinned** and **25 unpinned** clips (up to 4,000 characters per clip).
- **Delete (`✕`)**: Remove an individual clip.
- **Sync**: Tap **Sync** in the clipboard header to pull the latest system clipboard item manually.
- **Clear**: Removes all **unpinned** clips while keeping pinned ones.
- **ABC**: Returns to the letter keyboard.

You can turn off clipboard saving or wipe all saved clips under **Settings → Clipboard History Manager**.

---

## 8. Resize, One-Handed Mode & Floating Position

### Method A: Drag Directly on the Keyboard
1. Tap the **Resize icon** (`ic_resize`, beside the gear icon on the toolbar).
2. A **Resize & Position** overlay appears over the keys:
   - **Drag Top Edge**: Adjust **Keyboard Height** (`75%`–`135%`).
   - **Drag Left or Right Edge**: Adjust **Keyboard Width** (`70%`–`100%`) for one-handed typing.
   - **Drag Bottom Edge**: Lift the keyboard upward from the bottom (`0`–`100 dp`).
   - **Drag Center Grip (`✥ Drag to Move`)**: Slide the narrowed keyboard left/right across the screen and adjust vertical lift freely.
3. You can also tap quick presets in the Resize card: **`◀ Left 82%`**, **`Full 100%`**, **`Right 82% ▶`**, **`Reset`**, or **`Done`**.

### Method B: Fine-Tune in Settings
Open **Chalak Typer → Settings → Keyboard Size & Position** to see a live mini screen preview and adjust presets or sliders for **Keyboard Height**, **Keyboard Width**, **Horizontal Position**, and **Vertical Position (Bottom Lift)**.

---

## 9. Companion App Settings & Custom Tones

### Settings Tab
- **Gemini API Key & AI Engine**:
  - **Gemini Model (Interactions API)**:
    - **Gemini 4 Hydrogen** *(Recommended default)*
    - **Gemini 3.5 Flash-Lite** *(Ultra-fast, supports `Minimal` thinking)*
    - **Gemini 3.8 Flash** *(High intelligence Flash model)*
    - **Gemini 4 Neon** *(Paid tier frontier model)*
  - **Thinking Depth**: **Minimal (Flash-Lite)** *(active only when Flash-Lite is selected)*, **Low (Fastest for Hydrogen)**, **Medium (Balanced)**.
- **Translation**: Target Language (16 languages), **Preserve Original Tone**, and **Auto-Translate on Send**.
- **Keyboard & Haptics**:
  - **Haptic Feedback**: **Off** / **Light** (`10 ms`) / **Medium** (`18 ms`) / **Strong** (`28 ms`)
  - **Keypress Sound**, **Key Preview Popup**, **Dedicated Number Row**, and **Auto-Capitalize Sentences**
  - **Appearance**: **Dark**, **Light**, and **System**
  - **Accent Theme**: **Ocean Blue**, **Cyber Teal**, **Midnight Violet**, and **Amber Carbon**

### Tones Tab
Create custom AI rewrite presets that appear alongside the built-in tones on your keyboard:
1. Open the **Tones** tab.
2. Enter a **Chip Label** (e.g., `Executive Brief` or `Dev Standup`).
3. Enter a **Gemini System Instruction** (e.g., `Rewrite as 2 crisp bullet points with zero fluff...`).
4. Tap **Save Custom Prompt**.
5. You can edit or delete custom prompts at any time under **Saved Custom Prompts**.

---

## 10. Privacy & Protected Fields

- **Passwords & PINs**: Whenever you tap into a password, web password, or numeric PIN field, Chalak Typer displays **`Protected field — Gemini AI reading paused`**, disables Fix/Tone/Reply/Translate/Voice triggers, pauses word-history learning, and pauses recording new clipboard items.
- **Direct Connection**: AI requests go straight from your Android device to Google's `generativelanguage.googleapis.com` Interactions endpoint with `store = false` using your own key stored locally in Android DataStore Preferences.

---

## 11. Troubleshooting

| Problem | How to Fix It |
| :--- | :--- |
| **Play Protect blocks installation** | Make sure you downloaded **`ChalakTyper.apk`** (not `ChalakTyper-ScreenReader.apk`). If you see *"Play Protect doesn't recognize this app's developer"*, tap **More details → Install anyway**. |
| **`App not installed` error** | Uninstall any older or differently signed copy of Chalak Typer first, then reinstall `ChalakTyper.apk`. |
| **`HTTP 503` / servers overloaded** | Chalak Typer automatically retries transient 500/502/503/504 errors up to 2 times. If Google's servers remain busy, tap **Retry** or switch to **Gemini 3.5 Flash-Lite** or **Gemini 4 Hydrogen** in Settings. |
| **Invalid API key (`401` / `403`)** | Get a fresh key at [aistudio.google.com/api-keys](https://aistudio.google.com/api-keys) (avoid unrestricted `AIzaSy...` standard keys), paste it without extra spaces, check quota or billing in AI Studio, and tap **Validate Key**. |
| **Smart Reply asks you to copy a message first** | In the standard APK, copy the incoming message first, then tap **Reply**. |
| **Voice typing requests Microphone permission** | Open **Chalak Typer → Setup → Allow Mic** (or grant Microphone permission in Android App Info). |
| **Gboard words didn't sync automatically** | Check that **Gboard → Settings → Dictionary → Personal dictionary** actually has saved words, export it as `.zip`, and import it under **Chalak Typer → Settings → Import Gboard Dictionary**. |
