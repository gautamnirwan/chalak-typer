package com.chalaktyper.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.chalaktyper.BuildConfig
import com.chalaktyper.ChalakApplication
import com.chalaktyper.ai.GeminiErrorType
import com.chalaktyper.ai.GeminiResult
import com.chalaktyper.ai.GeminiService
import com.chalaktyper.clipboard.ClipboardClip
import com.chalaktyper.clipboard.ClipboardHistoryManager
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.CustomTonePrompt
import com.chalaktyper.data.KeyboardHeightOption
import com.chalaktyper.data.SettingsRepository
import com.chalaktyper.dictionary.WordRepository
import com.chalaktyper.dictionary.WordSuggestion
import com.chalaktyper.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ChalakInputMethodService : InputMethodService(),
    ChalakKeyboardView.Listener,
    AiToolbarView.Listener,
    KeyboardResizeOverlay.Listener,
    ClipboardPanelView.Listener,
    VoiceInputController.Callback {

    private sealed interface RetryableAction {
        data object GrammarFix : RetryableAction
        data class ToneRewrite(val tone: CustomTonePrompt) : RetryableAction
        data class Translate(val targetLanguage: String) : RetryableAction
        data class SmartReplyClipboard(val sourceMessage: String) : RetryableAction
        data class SmartReplyScreen(val chatContext: ChatScreenContext) : RetryableAction
        data class VoiceCleanup(val rawTranscript: String) : RetryableAction
    }

    private data class PendingPreview(
        val title: String,
        val snapshot: TextSnapshot,
        val suggestedText: String,
        val latencyMs: Long,
        val action: RetryableAction
    )

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var geminiService: GeminiService
    private lateinit var wordRepository: WordRepository
    private lateinit var clipboardHistoryManager: ClipboardHistoryManager
    private lateinit var voiceController: VoiceInputController

    private var rootContainer: LinearLayout? = null
    private var deckContainer: FrameLayout? = null
    private var aiToolbarView: AiToolbarView? = null
    private var keyboardView: ChalakKeyboardView? = null
    private var emojiPickerView: EmojiPickerView? = null
    private var clipboardPanelView: ClipboardPanelView? = null
    private var resizeOverlay: KeyboardResizeOverlay? = null

    private var clipboardManager: ClipboardManager? = null
    private val primaryClipListener = ClipboardManager.OnPrimaryClipChangedListener {
        clipboardHistoryManager.syncFromSystemClipboard(
            clipboardManager = clipboardManager,
            enabled = currentSettings.clipboardHistoryEnabled && !isProtectedInput
        )
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentSettings: AppSettings = AppSettings()
    private var liveResizeConfig: KeyboardLayoutConfig? = null
    private var keyboardMode: KeyboardMode = KeyboardMode.ALPHA
    private var shiftState: ShiftState = ShiftState.OFF
    private var actionMeta: ActionKeyMeta = KeyboardLayoutModel.resolveActionMeta(null)
    private var panelState: AiPanelState = AiPanelState.MainToolbar
    private var isProtectedInput: Boolean = false

    private var activeAiJob: Job? = null
    private var pendingPreview: PendingPreview? = null
    private var lastRetryAction: RetryableAction? = null
    private var lastUndoSnapshot: UndoSnapshot? = null
    private var lastAutoTranslatedOutput: String? = null

    private val autoDismissBannerRunnable = Runnable {
        if (panelState is AiPanelState.StatusBanner) {
            panelState = defaultIdlePanelState()
            refreshUi()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val container = (applicationContext as ChalakApplication).container
        settingsRepository = container.settingsRepository
        geminiService = container.geminiService
        wordRepository = container.wordRepository
        clipboardHistoryManager = container.clipboardHistoryManager
        voiceController = VoiceInputController(this, this)
        currentSettings = settingsRepository.settingsState.value

        clipboardManager = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.also { cm ->
            runCatching { cm.addPrimaryClipChangedListener(primaryClipListener) }
        }

        serviceScope.launch {
            settingsRepository.settingsState.collect { updated ->
                currentSettings = updated
                refreshUi()
            }
        }
        serviceScope.launch {
            clipboardHistoryManager.clipsState.collect {
                if (keyboardMode == KeyboardMode.CLIPBOARD) {
                    refreshUi()
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0E121B.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
                if ((right - left) != (oldRight - oldLeft) && (right - left) > 0) {
                    post {
                        applyDeckGeometry(
                            config = activeLayoutConfig(),
                            palette = ImePalette.resolve(this@ChalakInputMethodService, effectiveSettings())
                        )
                    }
                }
            }
        }

        val deckHolder = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val deckColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val keyboardFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val toolbar = AiToolbarView(this, this)
        val keyboard = ChalakKeyboardView(this).apply {
            listener = this@ChalakInputMethodService
        }
        val emoji = EmojiPickerView(
            context = this,
            onEmojiSelected = { emojiChar -> handleEmojiSelected(emojiChar) },
            onBackspace = { onBackspace(deleteWord = false) },
            onBackToKeyboard = { onSwitchMode(KeyboardMode.ALPHA) }
        ).apply {
            visibility = View.GONE
        }
        val clipboardPanel = ClipboardPanelView(
            context = this,
            listener = this
        ).apply {
            visibility = View.GONE
        }
        val overlay = KeyboardResizeOverlay(this, this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        keyboardFrame.addView(keyboard)
        keyboardFrame.addView(emoji)
        keyboardFrame.addView(clipboardPanel)
        keyboardFrame.addView(overlay)

        deckColumn.addView(toolbar)
        deckColumn.addView(keyboardFrame)
        deckHolder.addView(deckColumn)
        root.addView(deckHolder)

        rootContainer = root
        deckContainer = deckHolder
        aiToolbarView = toolbar
        keyboardView = keyboard
        emojiPickerView = emoji
        clipboardPanelView = clipboardPanel
        resizeOverlay = overlay

        refreshUi()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardView?.cancelInteractions()
        emojiPickerView?.cancelInteractions()
        activeAiJob?.cancel()
        voiceController.cancel()
        pendingPreview = null
        liveResizeConfig = null
        lastAutoTranslatedOutput = null
        keyboardMode = KeyboardMode.ALPHA
        isProtectedInput = InputConnectionHelper.isProtectedField(info)
        actionMeta = KeyboardLayoutModel.resolveActionMeta(info)
        panelState = defaultIdlePanelState()

        syncAutoCaps(info)
        if (currentSettings.syncSystemUserDictionary && !isProtectedInput) {
            wordRepository.refreshSystemDictionary()
        }
        if (currentSettings.clipboardHistoryEnabled && !isProtectedInput) {
            clipboardHistoryManager.syncFromSystemClipboard(clipboardManager, true)
        }
        refreshUi()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        if (keyboardMode == KeyboardMode.ALPHA && shiftState != ShiftState.CAPS_LOCK) {
            syncAutoCaps(currentInputEditorInfo)
            refreshKeyboardView()
        }
        syncWordSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        keyboardView?.cancelInteractions()
        emojiPickerView?.cancelInteractions()
        activeAiJob?.cancel()
        voiceController.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        pendingPreview = null
        liveResizeConfig = null
    }

    override fun onDestroy() {
        super.onDestroy()
        keyboardView?.cancelInteractions()
        emojiPickerView?.cancelInteractions()
        runCatching { clipboardManager?.removePrimaryClipChangedListener(primaryClipListener) }
        activeAiJob?.cancel()
        voiceController.destroy()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        serviceScope.cancel()
    }

    // --- ChalakKeyboardView.Listener ---

    override fun onCharacterKey(text: String) {
        val ic = currentInputConnection ?: return
        if (text.length == 1 && text[0] in WORD_BOUNDARY_PUNCTUATION) {
            learnTrailingWordBeforeSeparator(ic)
        }
        ic.commitText(text, 1)
        lastAutoTranslatedOutput = null

        if (keyboardMode == KeyboardMode.ALPHA && shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
        }
        if (keyboardMode == KeyboardMode.ALPHA && currentSettings.autoCapitalize) {
            syncAutoCaps(currentInputEditorInfo)
        }
        refreshKeyboardView()
        syncWordSuggestions()
    }

    override fun onBackspace(deleteWord: Boolean): Boolean {
        val didDelete = InputConnectionHelper.performSmartBackspace(currentInputConnection, deleteWord)
        if (!didDelete) {
            return false
        }
        lastAutoTranslatedOutput = null
        if (keyboardMode == KeyboardMode.ALPHA && currentSettings.autoCapitalize) {
            syncAutoCaps(currentInputEditorInfo)
            refreshKeyboardView()
        }
        syncWordSuggestions()
        return true
    }

    override fun onShiftTap(isDoubleTap: Boolean) {
        if (keyboardMode != KeyboardMode.ALPHA) return
        shiftState = when {
            isDoubleTap -> ShiftState.CAPS_LOCK
            shiftState == ShiftState.OFF -> ShiftState.SINGLE
            else -> ShiftState.OFF
        }
        refreshKeyboardView()
    }

    override fun onShiftLongPress() {
        if (keyboardMode != KeyboardMode.ALPHA) return
        shiftState = if (shiftState == ShiftState.CAPS_LOCK) ShiftState.OFF else ShiftState.CAPS_LOCK
        refreshKeyboardView()
    }

    override fun onSpaceTap() {
        val ic = currentInputConnection ?: return
        learnTrailingWordBeforeSeparator(ic)
        ic.commitText(" ", 1)
        lastAutoTranslatedOutput = null
        if (keyboardMode == KeyboardMode.ALPHA && currentSettings.autoCapitalize) {
            syncAutoCaps(currentInputEditorInfo)
            refreshKeyboardView()
        }
        syncWordSuggestions()
    }

    override fun onCursorSlide(deltaSteps: Int) {
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        if (extracted != null) {
            InputConnectionHelper.moveCursorHorizontal(ic, deltaSteps)
        } else {
            val keyCode = if (deltaSteps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            repeat(kotlin.math.abs(deltaSteps).coerceAtMost(4)) {
                sendDownUpKeyEvents(keyCode)
            }
        }
    }

    override fun onActionKey() {
        val ic = currentInputConnection ?: return

        // If Auto-Translate Mode is enabled, translate draft before performing send/action
        if (currentSettings.autoTranslateMode &&
            !isProtectedInput &&
            actionMeta.imeAction != EditorInfo.IME_ACTION_NONE
        ) {
            val snapshot = InputConnectionHelper.captureTextForAi(ic)
            if (snapshot != null && snapshot.text != lastAutoTranslatedOutput) {
                executeAutoTranslateBeforeSend(snapshot)
                return
            }
        }

        performEditorOrEnterAction()
    }

    override fun onSwitchMode(mode: KeyboardMode) {
        keyboardView?.cancelInteractions()
        emojiPickerView?.cancelInteractions()
        keyboardMode = mode
        refreshUi()
    }

    private fun handleEmojiSelected(emoji: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
        serviceScope.launch {
            settingsRepository.recordRecentEmoji(emoji)
        }
    }

    // --- AiToolbarView.Listener ---

    override fun onFixGrammarClick() {
        if (guardProtectedOrEmpty()) return
        val snapshot = captureFieldOrShowHint("Type or select text to fix grammar.") ?: return
        runRewriteAction(
            action = RetryableAction.GrammarFix,
            snapshot = snapshot,
            loadingText = "Fixing grammar & spelling...",
            previewTitle = "Grammar Fix"
        )
    }

    override fun onOpenTonePickerClick() {
        if (guardProtectedOrEmpty()) return
        panelState = AiPanelState.TonePicker
        refreshUi()
    }

    override fun onToneSelected(tone: CustomTonePrompt) {
        if (guardProtectedOrEmpty()) return
        val snapshot = captureFieldOrShowHint("Type or select text before choosing a tone.") ?: return
        runRewriteAction(
            action = RetryableAction.ToneRewrite(tone),
            snapshot = snapshot,
            loadingText = "Rewriting (${tone.name})...",
            previewTitle = "${tone.emoji} ${tone.name}"
        )
    }

    override fun onVoiceClick() {
        if (isProtectedInput) {
            showStatus("Voice AI is paused on protected fields.", isError = true)
            return
        }
        activeAiJob?.cancel()
        voiceController.startListening()
    }

    override fun onVoiceDoneClick() {
        voiceController.stopAndFinalize()
    }

    override fun onVoiceCancelClick() {
        voiceController.cancel()
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    override fun onSmartReplyClick() {
        if (isProtectedInput) {
            showStatus("Smart Reply is paused on protected fields.", isError = true)
            return
        }

        val activeAppPkg = currentInputEditorInfo?.packageName
        val screenContext = if (BuildConfig.HAS_SCREEN_READER && currentSettings.screenContextEnabled) {
            ScreenContextStore.getFreshContextOrNull()?.takeIf { ctx ->
                activeAppPkg == null || ctx.packageName == activeAppPkg
            }
        } else {
            null
        }

        if (screenContext != null) {
            runSmartReplyFromScreen(screenContext)
            return
        }

        val clipboardText = readClipboardText()
        if (!clipboardText.isNullOrBlank()) {
            runSmartReplyFromClipboard(clipboardText)
            return
        }

        val isSupportedChat = SupportedChatApps.isSupported(activeAppPkg)
        val needAccessibility = BuildConfig.HAS_SCREEN_READER &&
            isSupportedChat &&
            (!currentSettings.screenContextEnabled || !ScreenContextStore.serviceConnected.value)

        showStatus(
            message = when {
                needAccessibility -> "Enable Chat Screen Reader in Settings or copy a message first."
                BuildConfig.HAS_SCREEN_READER -> "Copy a message or open WhatsApp / Instagram / Telegram to get replies."
                else -> "Copy an incoming message first, then tap Reply."
            },
            isError = false,
            showSettings = needAccessibility
        )
    }

    override fun onSmartReplyChosen(reply: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val needsLeadingSpace = before.isNotEmpty() && !before.last().isWhitespace()
        val textToCommit = if (needsLeadingSpace) " $reply" else reply
        lastUndoSnapshot = InputConnectionHelper.commitTextAtCursor(ic, textToCommit)
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    override fun onTranslateNowClick() {
        if (guardProtectedOrEmpty()) return
        val snapshot = InputConnectionHelper.captureTextForAi(currentInputConnection)
        if (snapshot == null) {
            // If field is empty, open language/auto-translate controls instead of failing
            panelState = AiPanelState.TranslateControls
            refreshUi()
            return
        }
        val targetLang = currentSettings.targetLanguage
        runRewriteAction(
            action = RetryableAction.Translate(targetLang),
            snapshot = snapshot,
            loadingText = "Translating to $targetLang...",
            previewTitle = "🌐 Translated → $targetLang"
        )
    }

    override fun onOpenTranslateControlsClick() {
        if (guardProtectedOrEmpty()) return
        panelState = AiPanelState.TranslateControls
        refreshUi()
    }

    override fun onToggleAutoTranslate(enabled: Boolean) {
        serviceScope.launch {
            settingsRepository.setAutoTranslateMode(enabled)
        }
    }

    override fun onSelectTargetLanguage(language: String) {
        serviceScope.launch {
            settingsRepository.setTargetLanguage(language)
        }
    }

    override fun onPreviewReplaceClick() {
        val preview = pendingPreview ?: return
        val undo = InputConnectionHelper.replaceWithAiResult(
            ic = currentInputConnection,
            snapshot = preview.snapshot,
            replacement = preview.suggestedText
        )
        if (undo != null) {
            lastUndoSnapshot = undo
        }
        pendingPreview = null
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    override fun onPreviewRetryClick() {
        val action = pendingPreview?.action ?: lastRetryAction ?: return
        retryAction(action)
    }

    override fun onPreviewCancelClick() {
        activeAiJob?.cancel()
        pendingPreview = null
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    override fun onUndoClick() {
        val undo = lastUndoSnapshot ?: return
        val restored = InputConnectionHelper.undoAiReplacement(currentInputConnection, undo)
        lastUndoSnapshot = null
        if (restored) {
            showStatus("Restored original text.", isError = false)
        } else {
            panelState = defaultIdlePanelState()
            refreshUi()
        }
    }

    override fun onRetryLastActionClick() {
        val action = lastRetryAction ?: return
        retryAction(action)
    }

    override fun onOpenSettingsClick() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onDismissPanelClick() {
        activeAiJob?.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        pendingPreview = null
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    override fun onSuggestionChosen(suggestion: WordSuggestion) {
        val ic = currentInputConnection ?: return
        val ctx = InputConnectionHelper.captureTypingPrefixAndPrevWord(ic)
        InputConnectionHelper.replacePrefixWithSuggestion(
            ic = ic,
            prefixLength = ctx.currentPrefix.length,
            replacement = suggestion.insertWord,
            appendSpace = true
        )
        if (!isProtectedInput && !suggestion.insertWord.contains(' ')) {
            wordRepository.recordCommittedWord(
                word = suggestion.insertWord,
                previousWord = ctx.previousWord,
                enabled = currentSettings.learnTypingHistory
            )
        }
        lastAutoTranslatedOutput = null
        if (keyboardMode == KeyboardMode.ALPHA && shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
        }
        if (keyboardMode == KeyboardMode.ALPHA && currentSettings.autoCapitalize) {
            syncAutoCaps(currentInputEditorInfo)
            refreshKeyboardView()
        }
        syncWordSuggestions()
    }

    override fun onOpenResizeModeClick() {
        if (keyboardMode == KeyboardMode.EMOJI || keyboardMode == KeyboardMode.CLIPBOARD) {
            keyboardMode = KeyboardMode.ALPHA
        }
        val cfg = KeyboardLayoutConfig.fromSettings(currentSettings)
        liveResizeConfig = cfg
        panelState = AiPanelState.ResizeControls(cfg, fromDrag = false)
        refreshUi()
    }

    override fun onClipboardClick() {
        keyboardView?.cancelInteractions()
        emojiPickerView?.cancelInteractions()
        if (panelState is AiPanelState.ResizeControls) {
            liveResizeConfig = null
            panelState = defaultIdlePanelState()
        }
        if (keyboardMode == KeyboardMode.CLIPBOARD) {
            keyboardMode = KeyboardMode.ALPHA
        } else {
            if (currentSettings.clipboardHistoryEnabled && !isProtectedInput) {
                clipboardHistoryManager.syncFromSystemClipboard(clipboardManager, true)
            }
            keyboardMode = KeyboardMode.CLIPBOARD
        }
        refreshUi()
    }

    // --- ClipboardPanelView.Listener ---

    override fun onClipboardPasteClip(clip: ClipboardClip) {
        val ic = currentInputConnection ?: return
        val undo = InputConnectionHelper.commitTextAtCursor(ic, clip.text)
        if (undo != null) {
            lastUndoSnapshot = undo
        }
        lastAutoTranslatedOutput = null
        if (keyboardMode == KeyboardMode.ALPHA && currentSettings.autoCapitalize) {
            syncAutoCaps(currentInputEditorInfo)
        }
        syncWordSuggestions()
    }

    override fun onClipboardTogglePin(clipId: String) {
        clipboardHistoryManager.togglePin(clipId)
    }

    override fun onClipboardDeleteClip(clipId: String) {
        clipboardHistoryManager.deleteClip(clipId)
    }

    override fun onClipboardClearUnpinned() {
        clipboardHistoryManager.clearUnpinned()
    }

    override fun onClipboardSyncNowClick() {
        clipboardHistoryManager.syncFromSystemClipboard(
            clipboardManager = clipboardManager,
            enabled = true
        )
        refreshUi()
    }

    override fun onClipboardBackToKeyboard() {
        onSwitchMode(KeyboardMode.ALPHA)
    }

    override fun onResizePresetClick(config: KeyboardLayoutConfig) {
        val clamped = config.clamped()
        liveResizeConfig = clamped
        panelState = AiPanelState.ResizeControls(clamped, fromDrag = false)
        persistLayoutConfig(clamped)
        refreshUi()
    }

    override fun onResizeResetClick() {
        val defaults = KeyboardLayoutConfig()
        liveResizeConfig = defaults
        panelState = AiPanelState.ResizeControls(defaults, fromDrag = false)
        persistLayoutConfig(defaults)
        refreshUi()
    }

    override fun onResizeDoneClick() {
        liveResizeConfig?.let { persistLayoutConfig(it) }
        liveResizeConfig = null
        panelState = defaultIdlePanelState()
        refreshUi()
    }

    // --- KeyboardResizeOverlay.Listener ---

    override fun onDragLayoutPreview(config: KeyboardLayoutConfig) {
        liveResizeConfig = config
        val eff = effectiveSettings()
        val palette = ImePalette.resolve(this, eff)
        panelState = AiPanelState.ResizeControls(config, fromDrag = true)
        aiToolbarView?.renderState(
            state = panelState,
            settings = eff,
            palette = palette,
            canUndo = lastUndoSnapshot != null,
            suggestions = emptyList()
        )
        applyDeckGeometry(config, palette)
        refreshKeyboardView(palette)
    }

    override fun onDragLayoutCommit(config: KeyboardLayoutConfig) {
        liveResizeConfig = config
        persistLayoutConfig(config)
        if (panelState is AiPanelState.ResizeControls) {
            panelState = AiPanelState.ResizeControls(config, fromDrag = false)
            refreshUi()
        }
    }

    private fun persistLayoutConfig(config: KeyboardLayoutConfig) {
        serviceScope.launch {
            settingsRepository.setKeyboardDimensionsAndPosition(
                heightPercent = config.heightPercent,
                widthPercent = config.widthPercent,
                horizontalPositionPercent = config.horizontalPositionPercent,
                bottomOffsetDp = config.bottomOffsetDp
            )
        }
    }

    // --- VoiceInputController.Callback ---

    override fun onVoiceStarted() {
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        panelState = AiPanelState.VoiceListening(partialText = "", rmsdB = 0f)
        refreshUi()
    }

    override fun onVoicePartialResult(partialText: String) {
        if (panelState is AiPanelState.VoiceListening) {
            val currentRms = (panelState as AiPanelState.VoiceListening).rmsdB
            panelState = AiPanelState.VoiceListening(partialText = partialText, rmsdB = currentRms)
            refreshUi()
        }
    }

    override fun onVoiceRmsChanged(rmsdB: Float) {
        if (panelState is AiPanelState.VoiceListening) {
            val currentPartial = (panelState as AiPanelState.VoiceListening).partialText
            panelState = AiPanelState.VoiceListening(partialText = currentPartial, rmsdB = rmsdB)
            refreshUi()
        }
    }

    override fun onVoiceFinalResult(transcript: String) {
        runVoiceCleanupAction(transcript)
    }

    override fun onVoiceError(message: String, needsPermission: Boolean) {
        showStatus(
            message = message,
            isError = true,
            showSettings = needsPermission
        )
    }

    // --- Gemini Execution Orchestration ---

    private fun runRewriteAction(
        action: RetryableAction,
        snapshot: TextSnapshot,
        loadingText: String,
        previewTitle: String
    ) {
        activeAiJob?.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        lastRetryAction = action
        pendingPreview = null
        panelState = AiPanelState.Loading(loadingText)
        refreshUi()

        activeAiJob = serviceScope.launch {
            val result = when (action) {
                RetryableAction.GrammarFix ->
                    geminiService.fixGrammar(snapshot.text, currentSettings)
                is RetryableAction.ToneRewrite ->
                    geminiService.rewriteTone(snapshot.text, action.tone, currentSettings)
                is RetryableAction.Translate ->
                    geminiService.translateText(snapshot.text, action.targetLanguage, currentSettings)
                else -> return@launch
            }

            when (result) {
                is GeminiResult.Success -> {
                    val activeTab = when (action) {
                        RetryableAction.GrammarFix -> ToolbarTab.FIX
                        is RetryableAction.ToneRewrite -> ToolbarTab.TONE
                        is RetryableAction.Translate -> ToolbarTab.TRANSLATE
                        else -> ToolbarTab.NONE
                    }
                    pendingPreview = PendingPreview(
                        title = previewTitle,
                        snapshot = snapshot,
                        suggestedText = result.data,
                        latencyMs = result.latencyMs,
                        action = action
                    )
                    panelState = AiPanelState.PreviewBanner(
                        title = previewTitle,
                        suggestedText = result.data,
                        latencyMs = result.latencyMs,
                        activeTab = activeTab
                    )
                    refreshUi()
                }
                is GeminiResult.Failure -> handleGeminiFailure(result)
            }
        }
    }

    private fun runSmartReplyFromScreen(chatContext: ChatScreenContext) {
        activeAiJob?.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        val action = RetryableAction.SmartReplyScreen(chatContext)
        lastRetryAction = action
        val contactSuffix = chatContext.contactName?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        panelState = AiPanelState.Loading("Reading ${chatContext.appDisplayName}$contactSuffix...")
        refreshUi()

        activeAiJob = serviceScope.launch {
            when (val result = geminiService.generateSmartRepliesForThread(chatContext, currentSettings)) {
                is GeminiResult.Success -> {
                    panelState = AiPanelState.SmartReplies(
                        sourceTitle = "Smart Reply · ${chatContext.appDisplayName}$contactSuffix",
                        sourceSnippet = chatContext.latestIncomingMessage.orEmpty(),
                        replies = result.data
                    )
                    refreshUi()
                }
                is GeminiResult.Failure -> handleGeminiFailure(result)
            }
        }
    }

    private fun runSmartReplyFromClipboard(clipboardMessage: String) {
        activeAiJob?.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        val action = RetryableAction.SmartReplyClipboard(clipboardMessage)
        lastRetryAction = action
        panelState = AiPanelState.Loading("Generating smart replies...")
        refreshUi()

        activeAiJob = serviceScope.launch {
            when (val result = geminiService.generateSmartReplies(clipboardMessage, currentSettings)) {
                is GeminiResult.Success -> {
                    panelState = AiPanelState.SmartReplies(
                        sourceTitle = "Smart Reply from Clipboard",
                        sourceSnippet = clipboardMessage,
                        replies = result.data
                    )
                    refreshUi()
                }
                is GeminiResult.Failure -> handleGeminiFailure(result)
            }
        }
    }

    private fun runVoiceCleanupAction(rawTranscript: String) {
        activeAiJob?.cancel()
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        val action = RetryableAction.VoiceCleanup(rawTranscript)
        lastRetryAction = action
        panelState = AiPanelState.Loading("Formatting voice transcript...")
        refreshUi()

        activeAiJob = serviceScope.launch {
            val result = geminiService.cleanVoiceTranscript(rawTranscript, currentSettings)
            val ic = currentInputConnection
            val before = ic?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            val needsSpace = before.isNotEmpty() && !before.last().isWhitespace()

            when (result) {
                is GeminiResult.Success -> {
                    val toCommit = if (needsSpace) " ${result.data}" else result.data
                    lastUndoSnapshot = InputConnectionHelper.commitTextAtCursor(ic, toCommit)
                    showStatus(
                        message = "Voice formatted ✓",
                        isError = false,
                        showUndo = lastUndoSnapshot != null
                    )
                }
                is GeminiResult.Failure -> {
                    // Never lose user's dictated words on network/key failure: commit raw transcript as fallback
                    val fallbackText = if (needsSpace) " $rawTranscript" else rawTranscript
                    lastUndoSnapshot = InputConnectionHelper.commitTextAtCursor(ic, fallbackText)
                    showStatus(
                        message = "Inserted raw speech (${result.message})",
                        isError = true,
                        showSettings = result.type == GeminiErrorType.MISSING_API_KEY ||
                            result.type == GeminiErrorType.INVALID_API_KEY,
                        showUndo = lastUndoSnapshot != null
                    )
                }
            }
        }
    }

    private fun executeAutoTranslateBeforeSend(snapshot: TextSnapshot) {
        activeAiJob?.cancel()
        val targetLang = currentSettings.targetLanguage
        panelState = AiPanelState.Loading("Auto-translating to $targetLang...")
        refreshUi()

        activeAiJob = serviceScope.launch {
            when (val result = geminiService.translateText(snapshot.text, targetLang, currentSettings)) {
                is GeminiResult.Success -> {
                    lastUndoSnapshot = InputConnectionHelper.replaceWithAiResult(
                        ic = currentInputConnection,
                        snapshot = snapshot,
                        replacement = result.data
                    )
                    lastAutoTranslatedOutput = result.data
                    panelState = defaultIdlePanelState()
                    refreshUi()
                    performEditorOrEnterAction()
                }
                is GeminiResult.Failure -> handleGeminiFailure(result)
            }
        }
    }

    private fun retryAction(action: RetryableAction) {
        when (action) {
            RetryableAction.GrammarFix -> onFixGrammarClick()
            is RetryableAction.ToneRewrite -> onToneSelected(action.tone)
            is RetryableAction.Translate -> onTranslateNowClick()
            is RetryableAction.SmartReplyClipboard -> runSmartReplyFromClipboard(action.sourceMessage)
            is RetryableAction.SmartReplyScreen -> runSmartReplyFromScreen(action.chatContext)
            is RetryableAction.VoiceCleanup -> runVoiceCleanupAction(action.rawTranscript)
        }
    }

    private fun handleGeminiFailure(failure: GeminiResult.Failure) {
        val needsSettings = failure.type == GeminiErrorType.MISSING_API_KEY ||
            failure.type == GeminiErrorType.INVALID_API_KEY
        showStatus(
            message = failure.message,
            isError = true,
            showSettings = needsSettings,
            showRetry = !needsSettings && lastRetryAction != null
        )
    }

    private fun guardProtectedOrEmpty(): Boolean {
        if (isProtectedInput) {
            panelState = AiPanelState.ProtectedField
            refreshUi()
            return true
        }
        return false
    }

    private fun captureFieldOrShowHint(emptyHint: String): TextSnapshot? {
        val snapshot = InputConnectionHelper.captureTextForAi(currentInputConnection)
        if (snapshot == null) {
            showStatus(emptyHint, isError = false)
            return null
        }
        return snapshot
    }

    private fun showStatus(
        message: String,
        isError: Boolean,
        showSettings: Boolean = false,
        showRetry: Boolean = false,
        showUndo: Boolean = false
    ) {
        mainHandler.removeCallbacks(autoDismissBannerRunnable)
        panelState = AiPanelState.StatusBanner(
            message = message,
            isError = isError,
            showSettingsAction = showSettings,
            showRetryAction = showRetry,
            showUndoAction = showUndo
        )
        refreshUi()
        if (!isError && !showSettings) {
            mainHandler.postDelayed(autoDismissBannerRunnable, 4200L)
        }
    }

    private fun performEditorOrEnterAction() {
        val ic = currentInputConnection ?: return
        learnTrailingWordBeforeSeparator(ic)
        if (actionMeta.imeAction != EditorInfo.IME_ACTION_NONE) {
            val handled = ic.performEditorAction(actionMeta.imeAction)
            if (!handled) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun syncAutoCaps(info: EditorInfo?) {
        if (!currentSettings.autoCapitalize || info == null) {
            if (shiftState == ShiftState.SINGLE) shiftState = ShiftState.OFF
            return
        }
        val ic = currentInputConnection ?: return
        val caps = ic.getCursorCapsMode(info.inputType)
        shiftState = if (caps != 0) ShiftState.SINGLE else ShiftState.OFF
    }

    private fun readClipboardText(): String? {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()?.trim()
    }

    private fun defaultIdlePanelState(): AiPanelState {
        return if (isProtectedInput) AiPanelState.ProtectedField else AiPanelState.MainToolbar
    }

    private fun learnTrailingWordBeforeSeparator(ic: android.view.inputmethod.InputConnection) {
        if (isProtectedInput || !currentSettings.learnTypingHistory) return
        val before = ic.getTextBeforeCursor(96, 0)?.toString().orEmpty()
        val pair = InputConnectionHelper.extractCompletedWordBeforeSeparator(before) ?: return
        wordRepository.recordCommittedWord(
            word = pair.first,
            previousWord = pair.second,
            enabled = currentSettings.learnTypingHistory
        )
    }

    private fun computeCurrentSuggestions(): List<WordSuggestion> {
        if (!currentSettings.wordSuggestionsEnabled ||
            isProtectedInput ||
            keyboardMode == KeyboardMode.EMOJI ||
            keyboardMode == KeyboardMode.CLIPBOARD
        ) {
            return emptyList()
        }
        val prefixCtx = InputConnectionHelper.captureTypingPrefixAndPrevWord(currentInputConnection)
        if (prefixCtx.currentPrefix.isEmpty() && prefixCtx.previousWord == null) {
            return emptyList()
        }
        return wordRepository.getSuggestions(
            prefix = prefixCtx.currentPrefix,
            previousWord = prefixCtx.previousWord,
            settings = currentSettings,
            maxResults = 3
        )
    }

    private fun syncWordSuggestions() {
        aiToolbarView?.updateSuggestions(computeCurrentSuggestions())
    }

    private fun effectiveSettings(): AppSettings {
        val cfg = liveResizeConfig ?: return currentSettings
        return currentSettings.copy(
            keyboardHeight = KeyboardHeightOption.closestForPercent(cfg.heightPercent),
            keyboardHeightPercent = cfg.heightPercent,
            keyboardWidthPercent = cfg.widthPercent,
            keyboardHorizontalPositionPercent = cfg.horizontalPositionPercent,
            keyboardBottomOffsetDp = cfg.bottomOffsetDp
        )
    }

    private fun activeLayoutConfig(): KeyboardLayoutConfig =
        liveResizeConfig ?: KeyboardLayoutConfig.fromSettings(currentSettings)

    private fun refreshKeyboardView(
        palette: ImePalette = ImePalette.resolve(this, effectiveSettings())
    ) {
        keyboardView?.updateState(
            mode = keyboardMode,
            shiftState = shiftState,
            settings = effectiveSettings(),
            palette = palette,
            actionMeta = actionMeta
        )
    }

    private fun applyDeckGeometry(config: KeyboardLayoutConfig, palette: ImePalette) {
        val root = rootContainer ?: return
        val container = deckContainer ?: return
        val density = resources.displayMetrics.density
        val containerW = root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val placement = KeyboardLayoutMath.computeDeckPlacement(
            containerWidthPx = containerW,
            maxScreenHeightPx = screenH,
            density = density,
            config = config
        )
        val inResize = panelState is AiPanelState.ResizeControls
        val floatingLook = placement.isFloatingDeck || inResize

        if (floatingLook) {
            window?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            root.setBackgroundColor(Color.TRANSPARENT)
            window?.window?.navigationBarColor = palette.deckBackground
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * density
                setColor(palette.deckBackground)
                setStroke(
                    (1.5f * density).toInt().coerceAtLeast(1),
                    if (inResize) palette.primary else palette.outlineVariant
                )
            }
            container.clipToOutline = true
        } else {
            root.setBackgroundColor(palette.deckBackground)
            window?.window?.setBackgroundDrawable(ColorDrawable(palette.deckBackground))
            window?.window?.navigationBarColor = palette.deckBackground
            container.background = null
            container.clipToOutline = false
        }

        val lp = (container.layoutParams as? LinearLayout.LayoutParams)
            ?: LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        val targetW = if (config.widthPercent >= AppSettings.MAX_WIDTH_PERCENT) {
            ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            placement.deckWidthPx
        }
        val targetLeft = if (config.widthPercent >= AppSettings.MAX_WIDTH_PERCENT) 0 else placement.leftMarginPx
        val targetRight = if (config.widthPercent >= AppSettings.MAX_WIDTH_PERCENT) 0 else placement.rightMarginPx

        if (lp.width != targetW ||
            lp.leftMargin != targetLeft ||
            lp.rightMargin != targetRight ||
            lp.bottomMargin != placement.bottomOffsetPx
        ) {
            lp.width = targetW
            lp.leftMargin = targetLeft
            lp.rightMargin = targetRight
            lp.bottomMargin = placement.bottomOffsetPx
            container.layoutParams = lp
        }
    }

    private fun refreshUi() {
        val effSettings = effectiveSettings()
        val palette = ImePalette.resolve(this, effSettings)
        val cfg = activeLayoutConfig()
        applyDeckGeometry(cfg, palette)

        val effectivePanel = if (isProtectedInput && panelState is AiPanelState.MainToolbar) {
            AiPanelState.ProtectedField
        } else {
            panelState
        }
        val inResize = effectivePanel is AiPanelState.ResizeControls
        aiToolbarView?.renderState(
            state = effectivePanel,
            settings = effSettings,
            palette = palette,
            canUndo = lastUndoSnapshot != null,
            isClipboardActive = keyboardMode == KeyboardMode.CLIPBOARD && !inResize,
            suggestions = if (inResize) emptyList() else computeCurrentSuggestions()
        )

        val keyboard = keyboardView ?: return
        val emoji = emojiPickerView ?: return
        val clipboard = clipboardPanelView
        val overlay = resizeOverlay

        when {
            keyboardMode == KeyboardMode.EMOJI && !inResize -> {
                keyboard.cancelInteractions()
                keyboard.visibility = View.GONE
                clipboard?.visibility = View.GONE
                overlay?.visibility = View.GONE
                emoji.visibility = View.VISIBLE
                emoji.updateState(
                    recent = effSettings.recentEmojis,
                    palette = palette,
                    targetHeightPx = keyboard.currentKeyboardHeightPx()
                )
            }
            keyboardMode == KeyboardMode.CLIPBOARD && !inResize -> {
                keyboard.cancelInteractions()
                emoji.cancelInteractions()
                keyboard.visibility = View.GONE
                emoji.visibility = View.GONE
                overlay?.visibility = View.GONE
                clipboard?.visibility = View.VISIBLE
                clipboard?.updateState(
                    clips = clipboardHistoryManager.clipsState.value,
                    palette = palette,
                    historyEnabled = effSettings.clipboardHistoryEnabled,
                    isProtectedField = isProtectedInput,
                    targetHeightPx = keyboard.currentKeyboardHeightPx()
                )
            }
            else -> {
                emoji.cancelInteractions()
                emoji.visibility = View.GONE
                clipboard?.visibility = View.GONE
                keyboard.visibility = View.VISIBLE
                keyboard.updateState(
                    mode = keyboardMode,
                    shiftState = shiftState,
                    settings = effSettings,
                    palette = palette,
                    actionMeta = actionMeta
                )
                if (overlay != null) {
                    overlay.visibility = if (inResize) View.VISIBLE else View.GONE
                    if (inResize) {
                        overlay.updateState(
                            config = cfg,
                            palette = palette,
                            containerWidthProvider = {
                                rootContainer?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                            }
                        )
                    }
                }
            }
        }
    }

    companion object {
        private val WORD_BOUNDARY_PUNCTUATION = setOf('.', ',', '!', '?', ';', ':', ')')
    }
}
