package com.chalaktyper.ime

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.chalaktyper.R
import com.chalaktyper.ai.SmartReplySet
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.CustomTonePrompt
import com.chalaktyper.data.TargetLanguageOption
import com.chalaktyper.dictionary.WordSuggestion

sealed interface AiPanelState {
    data object MainToolbar : AiPanelState
    data object ProtectedField : AiPanelState
    data object TonePicker : AiPanelState
    data object TranslateControls : AiPanelState
    data class Loading(val label: String) : AiPanelState
    data class PreviewBanner(
        val title: String,
        val suggestedText: String,
        val latencyMs: Long,
        val activeTab: ToolbarTab = ToolbarTab.FIX
    ) : AiPanelState

    data class SmartReplies(
        val sourceTitle: String,
        val sourceSnippet: String,
        val replies: SmartReplySet
    ) : AiPanelState

    data class VoiceListening(
        val partialText: String,
        val rmsdB: Float
    ) : AiPanelState

    data class StatusBanner(
        val message: String,
        val isError: Boolean,
        val showSettingsAction: Boolean = false,
        val showRetryAction: Boolean = false,
        val showUndoAction: Boolean = false
    ) : AiPanelState

    data class ResizeControls(
        val config: KeyboardLayoutConfig,
        val fromDrag: Boolean = false
    ) : AiPanelState
}

enum class ToolbarTab {
    NONE,
    FIX,
    TONE,
    REPLY,
    TRANSLATE,
    RESIZE,
    VOICE
}

/**
 * Liquid Glass IME deck header matching the prototype layout:
 * - Expandable #ai-panel docked above the Top AI Toolbar
 * - Always-accessible Top AI Toolbar with Fix, Tone, Reply, Translate, optional Undo, Settings & Voice Mic
 */
class AiToolbarView(
    context: Context,
    private val listener: Listener
) : FrameLayout(context) {

    interface Listener {
        fun onFixGrammarClick()
        fun onOpenTonePickerClick()
        fun onToneSelected(tone: CustomTonePrompt)
        fun onVoiceClick()
        fun onVoiceDoneClick()
        fun onVoiceCancelClick()
        fun onSmartReplyClick()
        fun onSmartReplyChosen(reply: String)
        fun onTranslateNowClick()
        fun onOpenTranslateControlsClick()
        fun onToggleAutoTranslate(enabled: Boolean)
        fun onSelectTargetLanguage(language: String)
        fun onPreviewReplaceClick()
        fun onPreviewRetryClick()
        fun onPreviewCancelClick()
        fun onUndoClick()
        fun onRetryLastActionClick()
        fun onOpenSettingsClick()
        fun onDismissPanelClick()
        fun onSuggestionChosen(suggestion: WordSuggestion)
        fun onOpenResizeModeClick()
        fun onResizePresetClick(config: KeyboardLayoutConfig)
        fun onResizeResetClick()
        fun onResizeDoneClick()
        fun onClipboardClick()
    }

    private val density = context.resources.displayMetrics.density
    private var currentState: AiPanelState = AiPanelState.MainToolbar
    private var currentSettings: AppSettings = AppSettings()
    private var palette: ImePalette = ImePalette.resolve(context, currentSettings)
    private var canUndo: Boolean = false
    private var isClipboardActive: Boolean = false
    private var currentSuggestions: List<WordSuggestion> = emptyList()

    private var voiceTranscriptView: TextView? = null
    private var voiceMicBadge: View? = null
    private var suggestionStripContainer: LinearLayout? = null
    private var resizeSummaryView: TextView? = null

    init {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        render()
    }

    fun renderState(
        state: AiPanelState,
        settings: AppSettings,
        palette: ImePalette,
        canUndo: Boolean,
        isClipboardActive: Boolean = this.isClipboardActive,
        suggestions: List<WordSuggestion> = currentSuggestions
    ) {
        val prevState = currentState
        this.currentState = state
        this.currentSettings = settings
        this.palette = palette
        this.canUndo = canUndo
        this.isClipboardActive = isClipboardActive
        this.currentSuggestions = suggestions

        if (prevState is AiPanelState.VoiceListening && state is AiPanelState.VoiceListening) {
            voiceTranscriptView?.text = state.partialText.ifBlank {
                "Cleaning filler words & formatting..."
            }
            val scale = (1f + ((state.rmsdB.coerceIn(0f, 10f)) / 25f)).coerceIn(1f, 1.35f)
            voiceMicBadge?.scaleX = scale
            voiceMicBadge?.scaleY = scale
            populateSuggestionStrip()
            return
        }

        if (prevState is AiPanelState.ResizeControls && state is AiPanelState.ResizeControls && state.fromDrag) {
            resizeSummaryView?.text = formatResizeSummary(state.config)
            return
        }

        render()
    }

    fun updateSuggestions(suggestions: List<WordSuggestion>) {
        if (this.currentSuggestions == suggestions && suggestionStripContainer != null) {
            return
        }
        this.currentSuggestions = suggestions
        populateSuggestionStrip()
    }

    private fun render() {
        removeAllViews()
        voiceTranscriptView = null
        voiceMicBadge = null
        suggestionStripContainer = null
        resizeSummaryView = null

        val deckRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(20).toFloat(), dp(20).toFloat(),
                    dp(20).toFloat(), dp(20).toFloat(),
                    0f, 0f,
                    0f, 0f
                )
                setColor(palette.deckBackground)
            }
        }

        // Top hairline border matching Liquid Glass border-t
        deckRoot.addView(
            View(context).apply { setBackgroundColor(palette.outlineVariant) },
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
        )

        val panelContent: View? = when (val s = currentState) {
            AiPanelState.MainToolbar -> null
            AiPanelState.ProtectedField -> buildProtectedFieldBanner()
            AiPanelState.TonePicker -> buildTonePickerCard()
            AiPanelState.TranslateControls -> buildTranslateCard()
            is AiPanelState.Loading -> buildLoadingCard(s)
            is AiPanelState.PreviewBanner -> buildPreviewBannerCard(s)
            is AiPanelState.SmartReplies -> buildSmartRepliesCard(s)
            is AiPanelState.VoiceListening -> buildVoiceCard(s)
            is AiPanelState.StatusBanner -> buildStatusCard(s)
            is AiPanelState.ResizeControls -> buildResizeControlsCard(s)
        }

        if (panelContent != null) {
            val panelHolder = FrameLayout(context).apply {
                setPadding(dp(8), dp(8), dp(8), 0)
                addView(panelContent)
            }
            deckRoot.addView(panelHolder, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        if (currentState !is AiPanelState.ProtectedField) {
            deckRoot.addView(buildTopAiToolbar())
            val stripHost = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            suggestionStripContainer = stripHost
            deckRoot.addView(stripHost, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            populateSuggestionStrip()
        }

        addView(deckRoot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun populateSuggestionStrip() {
        val host = suggestionStripContainer ?: return
        host.removeAllViews()

        val shouldShow = currentSettings.wordSuggestionsEnabled &&
            currentSuggestions.isNotEmpty() &&
            currentState !is AiPanelState.ProtectedField &&
            currentState !is AiPanelState.ResizeControls
        if (!shouldShow) {
            host.visibility = View.GONE
            return
        }

        host.visibility = View.VISIBLE
        host.addView(
            View(context).apply { setBackgroundColor(palette.outlineVariant) },
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
        )

        val rowScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(5))
        }

        currentSuggestions.forEachIndexed { index, suggestion ->
            val labelText = if (suggestion.isShortcutMatch) {
                "⚡ ${suggestion.displayWord}"
            } else {
                suggestion.displayWord
            }
            val isLead = index == 0 && (suggestion.isShortcutMatch || currentSuggestions.size > 1)
            val pill = TextView(context).apply {
                text = labelText
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (isLead) palette.onSurface else palette.onSurfaceVariant)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (isLead) {
                    Typeface.create("sans-serif-medium", Typeface.BOLD)
                } else {
                    Typeface.DEFAULT
                }
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isLead) palette.surfaceHighest else palette.surfaceHigh)
                    setStroke(dp(1), if (isLead) palette.primary else palette.outlineVariant)
                }
                val lp = if (suggestion.displayWord.length <= 16) {
                    LinearLayout.LayoutParams(0, dp(30), 1f)
                } else {
                    LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30))
                }
                if (index < currentSuggestions.lastIndex) {
                    lp.marginEnd = dp(6)
                }
                layoutParams = lp
                setOnClickListener { listener.onSuggestionChosen(suggestion) }
            }
            row.addView(pill)
        }

        rowScroll.addView(row)
        host.addView(rowScroll)
    }

    private fun buildTopAiToolbar(): View {
        val activeTab = when (val s = currentState) {
            is AiPanelState.PreviewBanner -> s.activeTab
            AiPanelState.TonePicker -> ToolbarTab.TONE
            is AiPanelState.SmartReplies -> ToolbarTab.REPLY
            AiPanelState.TranslateControls -> ToolbarTab.TRANSLATE
            is AiPanelState.ResizeControls -> ToolbarTab.RESIZE
            is AiPanelState.VoiceListening -> ToolbarTab.VOICE
            else -> ToolbarTab.NONE
        }

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(6))
        }

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        chipsRow.addView(
            createToolbarChip(
                iconRes = R.drawable.ic_sparkles,
                label = "Fix",
                isActive = activeTab == ToolbarTab.FIX
            ) { listener.onFixGrammarClick() }
        )

        chipsRow.addView(
            createToolbarChip(
                iconRes = R.drawable.ic_tone,
                label = "Tone",
                isActive = activeTab == ToolbarTab.TONE
            ) {
                if (activeTab == ToolbarTab.TONE) listener.onDismissPanelClick()
                else listener.onOpenTonePickerClick()
            }
        )

        chipsRow.addView(
            createToolbarChip(
                iconRes = R.drawable.ic_reply,
                label = "Reply",
                isActive = activeTab == ToolbarTab.REPLY
            ) {
                if (activeTab == ToolbarTab.REPLY) listener.onDismissPanelClick()
                else listener.onSmartReplyClick()
            }
        )

        val translateLabel = if (currentSettings.autoTranslateMode) {
            "Auto · ${shortLang(currentSettings.targetLanguage)}"
        } else {
            "Translate"
        }
        chipsRow.addView(
            createToolbarChip(
                iconRes = R.drawable.ic_translate,
                label = translateLabel,
                isActive = activeTab == ToolbarTab.TRANSLATE || currentSettings.autoTranslateMode
            ) {
                if (activeTab == ToolbarTab.TRANSLATE) listener.onDismissPanelClick()
                else listener.onOpenTranslateControlsClick()
            }.apply {
                setOnLongClickListener {
                    listener.onTranslateNowClick()
                    true
                }
            }
        )

        if (canUndo) {
            chipsRow.addView(
                createToolbarChip(
                    iconRes = R.drawable.ic_undo,
                    label = "Undo",
                    isActive = false
                ) { listener.onUndoClick() }
            )
        }

        val resizeActive = activeTab == ToolbarTab.RESIZE
        chipsRow.addView(
            createCircleIconButton(
                iconRes = R.drawable.ic_resize,
                isActive = resizeActive,
                tint = if (resizeActive) palette.onPrimary else palette.onSurfaceVariant,
                bg = if (resizeActive) palette.primary else palette.surfaceHigh
            ) {
                if (resizeActive) listener.onResizeDoneClick() else listener.onOpenResizeModeClick()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6)
            }
        )

        chipsRow.addView(
            createCircleIconButton(
                iconRes = R.drawable.ic_settings,
                isActive = false,
                tint = palette.onSurfaceVariant,
                bg = palette.surfaceHigh
            ) { listener.onOpenSettingsClick() }
        )

        scroll.addView(chipsRow)
        bar.addView(scroll)

        // Pinned quick Clipboard button beside Voice Mic
        bar.addView(
            createCircleIconButton(
                iconRes = R.drawable.ic_clipboard,
                isActive = isClipboardActive,
                tint = if (isClipboardActive) palette.onPrimary else palette.onSurfaceVariant,
                bg = if (isClipboardActive) palette.primary else palette.surfaceHigh
            ) { listener.onClipboardClick() }.apply {
                (layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
            }
        )

        // Right-aligned circular Voice Mic button matching prototype
        val voiceActive = activeTab == ToolbarTab.VOICE
        bar.addView(
            createCircleIconButton(
                iconRes = R.drawable.ic_mic,
                isActive = voiceActive,
                tint = if (voiceActive) palette.onSecondary else palette.secondary,
                bg = if (voiceActive) palette.secondary else palette.surfaceHigh
            ) {
                if (voiceActive) listener.onVoiceCancelClick() else listener.onVoiceClick()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
            }
        )

        return bar
    }

    private fun buildPreviewBannerCard(state: AiPanelState.PreviewBanner): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.setPadding(dp(12), dp(10), dp(12), dp(10))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_sparkles)
            setColorFilter(palette.primary)
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
        }
        val title = TextView(context).apply {
            text = state.title
            setTextColor(palette.primary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val latency = TextView(context).apply {
            text = if (state.latencyMs > 0) "${state.latencyMs}ms" else ""
            setTextColor(palette.outline)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
        }
        header.addView(icon)
        header.addView(title)
        header.addView(latency)

        val bodyScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
                bottomMargin = dp(8)
            }
        }
        val body = TextView(context).apply {
            text = state.suggestedText
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxHeight = dp(76)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        bodyScroll.addView(body)

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        val retryBtn = createCircleIconButton(
            iconRes = R.drawable.ic_retry,
            isActive = false,
            tint = palette.onSurfaceVariant,
            bg = palette.surfaceHigh
        ) { listener.onPreviewRetryClick() }
        val cancelBtn = createSecondaryButton("Cancel") { listener.onPreviewCancelClick() }
        val replaceBtn = createPrimaryButton("Replace") { listener.onPreviewReplaceClick() }

        footer.addView(retryBtn)
        footer.addView(cancelBtn)
        footer.addView(replaceBtn)

        card.addView(header)
        card.addView(bodyScroll)
        card.addView(footer)
        return card
    }

    private fun buildTonePickerCard(): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.setPadding(dp(10), dp(8), dp(10), dp(10))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val title = TextView(context).apply {
            text = "Select Tone"
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val hint = TextView(context).apply {
            text = "Tap to paraphrase"
            setTextColor(palette.outline)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }
        val close = createCloseMiniButton { listener.onDismissPanelClick() }
        header.addView(title)
        header.addView(hint)
        header.addView(close)

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chips = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        currentSettings.allTones.forEachIndexed { index, tone ->
            val label = if (tone.isBuiltin) tone.name else "${tone.emoji} ${tone.name}"
            chips.addView(
                createPillChip(
                    text = label,
                    selected = index == 0 && tone.isBuiltin,
                    highlightBorder = !tone.isBuiltin
                ) { listener.onToneSelected(tone) }
            )
        }
        scroll.addView(chips)

        card.addView(header)
        card.addView(scroll)
        return card
    }

    private fun buildSmartRepliesCard(state: AiPanelState.SmartReplies): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.setPadding(dp(10), dp(8), dp(10), dp(8))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        val title = TextView(context).apply {
            text = state.sourceTitle
            setTextColor(palette.secondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val count = TextView(context).apply {
            text = "3 options"
            setTextColor(palette.outline)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        }
        header.addView(title)
        header.addView(count)
        header.addView(createCloseMiniButton { listener.onDismissPanelClick() })

        card.addView(header)
        if (state.sourceSnippet.isNotBlank()) {
            val snippet = TextView(context).apply {
                text = "“${state.sourceSnippet.replace("\n", " ").take(72)}”"
                setTextColor(palette.onSurfaceVariant)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dp(6))
            }
            card.addView(snippet)
        }
        card.addView(createReplyRow("Positive:", state.replies.positive, palette.primary))
        card.addView(createReplyRow("Neutral:", state.replies.neutral, palette.secondary))
        card.addView(createReplyRow("Negative:", state.replies.negative, palette.tertiary, isLast = true))
        return card
    }

    private fun createReplyRow(prefix: String, body: String, prefixColor: Int, isLast: Boolean = false): View {
        val spanned = SpannableStringBuilder().apply {
            append(prefix)
            setSpan(ForegroundColorSpan(prefixColor), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append(" ")
            append(body)
        }
        return TextView(context).apply {
            text = spanned
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(palette.surfaceHigh)
                setStroke(dp(1), palette.outlineVariant)
            }
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                if (!isLast) bottomMargin = dp(5)
            }
            setOnClickListener { listener.onSmartReplyChosen(body) }
        }
    }

    private fun buildVoiceCard(state: AiPanelState.VoiceListening): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(12), dp(10), dp(12), dp(10))

        val micCircle = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.secondary)
            }
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_mic)
                    setColorFilter(palette.onSecondary)
                    layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                }
            )
        }
        voiceMicBadge = micCircle

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val title = TextView(context).apply {
            text = "AI Voice Typing"
            setTextColor(palette.secondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        val subtitle = TextView(context).apply {
            text = state.partialText.ifBlank { "Cleaning filler words & formatting..." }
            setTextColor(palette.onSurfaceVariant)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.START
        }
        voiceTranscriptView = subtitle
        textCol.addView(title)
        textCol.addView(subtitle)

        val cancelBtn = createSecondaryButton("Cancel") { listener.onVoiceCancelClick() }
        val insertBtn = createPrimaryButton("Insert") { listener.onVoiceDoneClick() }

        card.addView(micCircle)
        card.addView(textCol)
        card.addView(cancelBtn)
        card.addView(insertBtn)
        return card
    }

    private fun buildTranslateCard(): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.setPadding(dp(10), dp(8), dp(10), dp(10))

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_translate)
            setColorFilter(palette.secondary)
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
        }
        val label = TextView(context).apply {
            text = "EN → ${currentSettings.targetLanguage}"
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val autoToggle = createPillChip(
            text = if (currentSettings.autoTranslateMode) "Auto: ON" else "Auto: OFF",
            selected = currentSettings.autoTranslateMode
        ) {
            listener.onToggleAutoTranslate(!currentSettings.autoTranslateMode)
        }
        val translateDraftBtn = createPrimaryButton("Translate Draft") {
            listener.onTranslateNowClick()
        }

        topRow.addView(icon)
        topRow.addView(label)
        topRow.addView(autoToggle)
        topRow.addView(translateDraftBtn)

        val langScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val langRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        TargetLanguageOption.supportedLanguages.forEach { lang ->
            val selected = lang.name.equals(currentSettings.targetLanguage, ignoreCase = true)
            langRow.addView(
                createPillChip(
                    text = "${lang.flag} ${lang.name}",
                    selected = selected
                ) {
                    listener.onSelectTargetLanguage(lang.name)
                }
            )
        }
        langScroll.addView(langRow)

        card.addView(topRow)
        card.addView(langScroll)
        return card
    }

    private fun buildLoadingCard(state: AiPanelState.Loading): View {
        val card = createGlassCardContainer(borderColor = palette.outlineVariant)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(12), dp(9), dp(10), dp(9))

        val spinner = ProgressBar(context).apply {
            isIndeterminate = true
            indeterminateDrawable?.setTint(palette.primary)
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) }
        }
        val text = TextView(context).apply {
            text = state.label
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val cancelBtn = createSecondaryButton("Cancel") { listener.onPreviewCancelClick() }
        card.addView(spinner)
        card.addView(text)
        card.addView(cancelBtn)
        return card
    }

    private fun buildResizeControlsCard(state: AiPanelState.ResizeControls): View {
        val card = createGlassCardContainer(borderColor = palette.primary)
        card.setPadding(dp(10), dp(8), dp(10), dp(10))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_resize)
            setColorFilter(palette.primary)
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
        }
        val title = TextView(context).apply {
            text = "Resize & Position"
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val summary = TextView(context).apply {
            text = formatResizeSummary(state.config)
            setTextColor(palette.primary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
        }
        resizeSummaryView = summary
        header.addView(icon)
        header.addView(title)
        header.addView(summary)

        val presetsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        val presetsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cfg = state.config
        val leftSelected = cfg.widthPercent in 78..88 && cfg.horizontalPositionPercent <= 15
        val rightSelected = cfg.widthPercent in 78..88 && cfg.horizontalPositionPercent >= 85
        val fullSelected = cfg.widthPercent == AppSettings.MAX_WIDTH_PERCENT

        presetsRow.addView(
            createPillChip("◀ Left 82%", selected = leftSelected) {
                listener.onResizePresetClick(
                    cfg.copy(widthPercent = 82, horizontalPositionPercent = 0)
                )
            }
        )
        presetsRow.addView(
            createPillChip("Full 100%", selected = fullSelected) {
                listener.onResizePresetClick(
                    cfg.copy(
                        widthPercent = AppSettings.DEFAULT_WIDTH_PERCENT,
                        horizontalPositionPercent = AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT
                    )
                )
            }
        )
        presetsRow.addView(
            createPillChip("Right 82% ▶", selected = rightSelected) {
                listener.onResizePresetClick(
                    cfg.copy(widthPercent = 82, horizontalPositionPercent = 100)
                )
            }
        )
        presetsScroll.addView(presetsRow)

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        footer.addView(createSecondaryButton("Reset") { listener.onResizeResetClick() })
        footer.addView(createPrimaryButton("Done") { listener.onResizeDoneClick() })

        card.addView(header)
        card.addView(presetsScroll)
        card.addView(footer)
        return card
    }

    private fun formatResizeSummary(config: KeyboardLayoutConfig): String =
        "W ${config.widthPercent}% · H ${config.heightPercent}% · ↑ ${config.bottomOffsetDp}dp"

    private fun buildProtectedFieldBanner(): View {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(10), dp(10))
        }
        val lockIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_lock)
            setColorFilter(palette.warning)
            layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(8) }
        }
        val label = TextView(context).apply {
            text = "Protected field — Gemini AI reading paused"
            setTextColor(palette.warning)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val clipBtn = createCircleIconButton(
            iconRes = R.drawable.ic_clipboard,
            isActive = isClipboardActive,
            tint = if (isClipboardActive) palette.onPrimary else palette.onSurfaceVariant,
            bg = if (isClipboardActive) palette.primary else palette.surfaceHigh
        ) { listener.onClipboardClick() }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6)
        }
        val resizeBtn = createCircleIconButton(
            iconRes = R.drawable.ic_resize,
            isActive = false,
            tint = palette.onSurfaceVariant,
            bg = palette.surfaceHigh
        ) { listener.onOpenResizeModeClick() }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6)
        }
        val settingsBtn = createCircleIconButton(
            iconRes = R.drawable.ic_settings,
            isActive = false,
            tint = palette.onSurfaceVariant,
            bg = palette.surfaceHigh
        ) { listener.onOpenSettingsClick() }

        bar.addView(lockIcon)
        bar.addView(label)
        bar.addView(clipBtn)
        bar.addView(resizeBtn)
        bar.addView(settingsBtn)
        return bar
    }

    private fun buildStatusCard(state: AiPanelState.StatusBanner): View {
        val card = createGlassCardContainer(
            borderColor = if (state.isError) palette.error else palette.outlineVariant
        )
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(10), dp(8), dp(8), dp(8))

        val messageView = TextView(context).apply {
            text = state.message
            setTextColor(if (state.isError) palette.error else palette.success)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        card.addView(messageView)

        if (state.showSettingsAction) {
            card.addView(createPrimaryButton("Settings") { listener.onOpenSettingsClick() })
        }
        if (state.showRetryAction) {
            card.addView(createSecondaryButton("Retry") { listener.onRetryLastActionClick() })
        }
        if (state.showUndoAction) {
            card.addView(createSecondaryButton("Undo") { listener.onUndoClick() })
        }
        card.addView(createCloseMiniButton { listener.onDismissPanelClick() })
        return card
    }

    private fun createGlassCardContainer(borderColor: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(palette.cardBackground)
                setStroke(dp(1), borderColor)
            }
        }
    }

    private fun createToolbarChip(
        iconRes: Int,
        label: String,
        isActive: Boolean,
        onClick: () -> Unit
    ): View {
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(if (isActive) palette.primary else palette.surfaceHigh)
                if (!isActive) setStroke(dp(1), palette.outlineVariant)
            }
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(32)).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(if (isActive) palette.onPrimary else palette.onSurface)
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(5) }
        }
        val tv = TextView(context).apply {
            text = label
            setTextColor(if (isActive) palette.onPrimary else palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        pill.addView(icon)
        pill.addView(tv)
        return pill
    }

    private fun createPillChip(
        text: String,
        selected: Boolean,
        highlightBorder: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(if (selected) palette.onPrimary else palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(if (selected) palette.primary else palette.surfaceHigh)
                if (!selected) {
                    setStroke(dp(1), if (highlightBorder) palette.primary else palette.outlineVariant)
                }
            }
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createPrimaryButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(palette.onPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(palette.primary)
            }
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(31)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createSecondaryButton(text: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(palette.surfaceHigh)
                setStroke(dp(1), palette.outlineVariant)
            }
            layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(31)).apply {
                marginStart = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createCircleIconButton(
        iconRes: Int,
        isActive: Boolean,
        tint: Int,
        bg: Int,
        onClick: () -> Unit
    ): View {
        return FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bg)
                if (!isActive) setStroke(dp(1), palette.outlineVariant)
            }
            addView(
                ImageView(context).apply {
                    setImageResource(iconRes)
                    setColorFilter(tint)
                    layoutParams = FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER)
                }
            )
            setOnClickListener { onClick() }
        }
    }

    private fun createCloseMiniButton(onClick: () -> Unit): View {
        return createCircleIconButton(
            iconRes = R.drawable.ic_close,
            isActive = false,
            tint = palette.onSurfaceVariant,
            bg = palette.surfaceHigh,
            onClick = onClick
        ).apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = dp(4)
        }
    }

    private fun shortLang(language: String): String = when (language.lowercase()) {
        "spanish" -> "ES"
        "french" -> "FR"
        "german" -> "DE"
        "hindi" -> "HI"
        "hinglish" -> "HING"
        "japanese" -> "JA"
        "korean" -> "KO"
        "chinese (simplified)" -> "ZH"
        "portuguese" -> "PT"
        "italian" -> "IT"
        "arabic" -> "AR"
        "russian" -> "RU"
        "dutch" -> "NL"
        "turkish" -> "TR"
        "indonesian" -> "ID"
        "english" -> "EN"
        else -> language.take(3).uppercase()
    }

    private fun dp(value: Int): Int = (value * density).toInt()
}
