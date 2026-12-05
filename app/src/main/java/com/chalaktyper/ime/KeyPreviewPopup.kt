package com.chalaktyper.ime

import android.content.Context
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.chalaktyper.data.AppSettings

/**
 * Floating Liquid Glass preview bubble above pressed keys, plus alternate-character strip on long-press.
 */
class KeyPreviewPopup(private val context: Context) {

    private var previewPopup: PopupWindow? = null
    private var previewText: TextView? = null

    private var alternatesPopup: PopupWindow? = null
    private var alternatesContainer: LinearLayout? = null
    private var alternateLabels: List<String> = emptyList()
    private var selectedAlternateIndex: Int = 0
    private var palette: ImePalette = ImePalette.resolve(context, AppSettings())
    private var popupOriginX: Int = 0
    private var itemWidthPx: Int = 0

    fun setPalette(palette: ImePalette) {
        this.palette = palette
    }

    fun showKeyPreview(anchor: View, keyRect: RectF, label: String) {
        if (label.isBlank()) {
            dismissKeyPreview()
            return
        }
        val tv = previewText ?: TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            previewText = this
        }

        val density = context.resources.displayMetrics.density
        val width = (52 * density).toInt().coerceAtLeast(keyRect.width().toInt() + (12 * density).toInt())
        val height = (56 * density).toInt()

        tv.text = label
        tv.setTextColor(palette.onSurface)
        tv.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * density
            setColor(palette.surfaceHighest)
            setStroke((1.5f * density).toInt(), palette.primary)
        }

        val popup = previewPopup ?: PopupWindow(tv, width, height, false).apply {
            isTouchable = false
            isClippingEnabled = false
            elevation = 10f * density
            previewPopup = this
        }

        val anchorLocation = IntArray(2)
        anchor.getLocationInWindow(anchorLocation)

        val x = anchorLocation[0] + keyRect.centerX().toInt() - (width / 2)
        val y = anchorLocation[1] + keyRect.top.toInt() - height - (8 * density).toInt()

        if (popup.isShowing) {
            popup.update(x, y, width, height)
        } else {
            popup.width = width
            popup.height = height
            popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        }
    }

    fun dismissKeyPreview() {
        runCatching { previewPopup?.dismiss() }
    }

    fun showAlternates(anchor: View, keyRect: RectF, alternates: List<String>) {
        if (alternates.isEmpty()) return
        dismissKeyPreview()
        alternateLabels = alternates
        selectedAlternateIndex = 0

        val density = context.resources.displayMetrics.density
        itemWidthPx = (40 * density).toInt()
        val itemHeightPx = (46 * density).toInt()
        val pad = (4 * density).toInt()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * density
                setColor(palette.surfaceContainer)
                setStroke((1.5f * density).toInt(), palette.outlineVariant)
            }
        }

        alternates.forEachIndexed { index, ch ->
            val tv = TextView(context).apply {
                text = ch
                gravity = Gravity.CENTER
                setTextColor(if (index == 0) palette.onPrimary else palette.onSurface)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                layoutParams = LinearLayout.LayoutParams(itemWidthPx, itemHeightPx)
                background = createAlternateItemBg(index == 0, density)
            }
            container.addView(tv)
        }

        alternatesContainer = container
        val totalWidth = (alternates.size * itemWidthPx) + (pad * 2)
        val totalHeight = itemHeightPx + (pad * 2)

        val popup = alternatesPopup?.apply { dismiss() }
            ?: PopupWindow(container, totalWidth, totalHeight, false).apply {
                isTouchable = false
                isClippingEnabled = false
                elevation = 12f * density
            }
        popup.contentView = container
        popup.width = totalWidth
        popup.height = totalHeight
        alternatesPopup = popup

        val anchorLocation = IntArray(2)
        anchor.getLocationInWindow(anchorLocation)
        val desiredX = anchorLocation[0] + keyRect.centerX().toInt() - (totalWidth / 2)
        val maxX = anchor.resources.displayMetrics.widthPixels - totalWidth - (8 * density).toInt()
        val clampedX = desiredX.coerceIn((8 * density).toInt(), maxX.coerceAtLeast((8 * density).toInt()))
        val y = anchorLocation[1] + keyRect.top.toInt() - totalHeight - (10 * density).toInt()

        popupOriginX = clampedX - anchorLocation[0]
        popup.showAtLocation(anchor, Gravity.NO_GRAVITY, clampedX, y)
    }

    fun updateAlternateSelection(touchXInAnchor: Float) {
        val container = alternatesContainer ?: return
        if (alternateLabels.isEmpty() || itemWidthPx <= 0) return

        val density = context.resources.displayMetrics.density
        val relativeX = touchXInAnchor - popupOriginX - (4 * density)
        val newIndex = (relativeX / itemWidthPx).toInt().coerceIn(0, alternateLabels.lastIndex)
        if (newIndex != selectedAlternateIndex) {
            selectedAlternateIndex = newIndex
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i) as? TextView
                val selected = i == newIndex
                child?.setTextColor(if (selected) palette.onPrimary else palette.onSurface)
                child?.background = createAlternateItemBg(selected, density)
            }
        }
    }

    fun consumeSelectedAlternate(): String? {
        val selected = alternateLabels.getOrNull(selectedAlternateIndex)
        dismissAlternates()
        return selected
    }

    fun isShowingAlternates(): Boolean = alternatesPopup?.isShowing == true

    fun dismissAlternates() {
        runCatching { alternatesPopup?.dismiss() }
        alternatesContainer = null
        alternateLabels = emptyList()
    }

    fun dismissAll() {
        dismissKeyPreview()
        dismissAlternates()
    }

    private fun createAlternateItemBg(selected: Boolean, density: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * density
            setColor(if (selected) palette.primary else Color.TRANSPARENT)
        }
    }
}
