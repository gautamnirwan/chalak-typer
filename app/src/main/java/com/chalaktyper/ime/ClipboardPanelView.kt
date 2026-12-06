package com.chalaktyper.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.chalaktyper.R
import com.chalaktyper.clipboard.ClipboardClip
import com.chalaktyper.data.AppSettings

/**
 * In-keyboard Liquid Glass Clipboard Manager panel displaying pinned & recent clips
 * with 1-tap paste, pin/unpin, single-clip delete, clear unpinned, and system paste fallback.
 */
class ClipboardPanelView(
    context: Context,
    private val listener: Listener
) : LinearLayout(context) {

    interface Listener {
        fun onClipboardPasteClip(clip: ClipboardClip)
        fun onClipboardTogglePin(clipId: String)
        fun onClipboardDeleteClip(clipId: String)
        fun onClipboardClearUnpinned()
        fun onClipboardSyncNowClick()
        fun onClipboardBackToKeyboard()
    }

    private val density = context.resources.displayMetrics.density
    private var palette: ImePalette = ImePalette.resolve(context, AppSettings())
    private var clips: List<ClipboardClip> = emptyList()
    private var historyEnabled: Boolean = true
    private var isProtectedField: Boolean = false

    private val abcButton: TextView
    private val titleView: TextView
    private val subtitleView: TextView
    private val syncButton: TextView
    private val clearButton: TextView
    private val scrollView: ScrollView
    private val listContainer: LinearLayout

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.TRANSPARENT)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        abcButton = TextView(context).apply {
            text = "ABC"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LayoutParams(dp(50), dp(32)).apply { marginEnd = dp(8) }
            setOnClickListener { listener.onClipboardBackToKeyboard() }
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        titleView = TextView(context).apply {
            text = "Clipboard"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
        }
        subtitleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(titleView)
        titleCol.addView(subtitleView)

        syncButton = TextView(context).apply {
            text = "Sync"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { listener.onClipboardSyncNowClick() }
        }

        clearButton = TextView(context).apply {
            text = "Clear"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(30))
            setOnClickListener { listener.onClipboardClearUnpinned() }
        }

        header.addView(abcButton)
        header.addView(titleCol)
        header.addView(syncButton)
        header.addView(clearButton)

        scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(8))
        }
        scrollView.addView(listContainer)

        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scrollView)
    }

    fun updateState(
        clips: List<ClipboardClip>,
        palette: ImePalette,
        historyEnabled: Boolean,
        isProtectedField: Boolean,
        targetHeightPx: Int
    ) {
        this.clips = clips
        this.palette = palette
        this.historyEnabled = historyEnabled
        this.isProtectedField = isProtectedField

        val lp = layoutParams
        if (lp != null && lp.height != targetHeightPx) {
            lp.height = targetHeightPx
            layoutParams = lp
        }

        render()
    }

    private fun render() {
        abcButton.setTextColor(palette.onSurface)
        abcButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(palette.keyFuncFill)
            setStroke(dp(1), palette.keyBorder)
        }

        titleView.setTextColor(palette.onSurface)
        subtitleView.setTextColor(palette.onSurfaceVariant)
        subtitleView.text = when {
            isProtectedField -> "Protected field · history paused"
            !historyEnabled -> "History saving off in Settings"
            clips.isEmpty() -> "No saved clips yet"
            else -> "${clips.size} saved · tap any clip to paste"
        }

        syncButton.setTextColor(palette.primary)
        syncButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(palette.surfaceHigh)
            setStroke(dp(1), palette.outlineVariant)
        }

        val hasUnpinned = clips.any { !it.isPinned }
        clearButton.visibility = if (hasUnpinned) View.VISIBLE else View.GONE
        clearButton.setTextColor(palette.onSurfaceVariant)
        clearButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(palette.surfaceHigh)
            setStroke(dp(1), palette.outlineVariant)
        }

        listContainer.removeAllViews()

        if (clips.isEmpty()) {
            listContainer.addView(buildEmptyCard())
            return
        }

        clips.forEach { clip ->
            listContainer.addView(buildClipCard(clip))
        }
    }

    private fun buildClipCard(clip: ClipboardClip): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(8), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * density
                setColor(palette.cardBackground)
                setStroke(dp(1), if (clip.isPinned) palette.primary else palette.outlineVariant)
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            setOnClickListener { listener.onClipboardPasteClip(clip) }
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }

        if (clip.isPinned) {
            val badge = TextView(context).apply {
                text = "PINNED"
                setTextColor(palette.primary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            textCol.addView(badge)
        }

        val clipBody = TextView(context).apply {
            text = clip.text.replace('\n', ' ')
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(clipBody)
        card.addView(textCol)

        val pinBtn = createActionIcon(
            iconRes = R.drawable.ic_pin,
            tint = if (clip.isPinned) palette.onPrimary else palette.onSurfaceVariant,
            bg = if (clip.isPinned) palette.primary else palette.surfaceHigh
        ) { listener.onClipboardTogglePin(clip.id) }.apply {
            (layoutParams as LayoutParams).marginEnd = dp(6)
        }

        val deleteBtn = createActionIcon(
            iconRes = R.drawable.ic_close,
            tint = palette.onSurfaceVariant,
            bg = palette.surfaceHigh
        ) { listener.onClipboardDeleteClip(clip.id) }

        card.addView(pinBtn)
        card.addView(deleteBtn)
        return card
    }

    private fun buildEmptyCard(): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(22), dp(16), dp(22))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * density
                setColor(palette.cardBackground)
                setStroke(dp(1), palette.outlineVariant)
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_clipboard)
            setColorFilter(palette.primary)
            layoutParams = LayoutParams(dp(26), dp(26)).apply { bottomMargin = dp(8) }
        }
        val heading = TextView(context).apply {
            text = "Your clipboard is empty"
            setTextColor(palette.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val body = TextView(context).apply {
            text = "Copy any text in WhatsApp, Chrome, or another app. Tap Sync above or reopen keyboard to paste it here."
            setTextColor(palette.onSurfaceVariant)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        card.addView(icon)
        card.addView(heading)
        card.addView(body)
        return card
    }

    private fun createActionIcon(
        iconRes: Int,
        tint: Int,
        bg: Int,
        onClick: () -> Unit
    ): View {
        return FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(30), dp(30))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bg)
                setStroke(dp(1), palette.outlineVariant)
            }
            addView(
                ImageView(context).apply {
                    setImageResource(iconRes)
                    setColorFilter(tint)
                    layoutParams = FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER)
                }
            )
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()
}
