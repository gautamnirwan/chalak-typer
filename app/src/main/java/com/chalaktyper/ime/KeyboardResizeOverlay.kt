package com.chalaktyper.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Interactive overlay rendered over the key area while Resize & Position Mode is active.
 * Tracks raw screen coordinates so dragging edges/center updates width, height, horizontal
 * alignment, and vertical lift without feedback jitter.
 */
class KeyboardResizeOverlay(
    context: Context,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onDragLayoutPreview(config: KeyboardLayoutConfig)
        fun onDragLayoutCommit(config: KeyboardLayoutConfig)
    }

    private val density = context.resources.displayMetrics.density
    private var palette: ImePalette = ImePalette.resolve(context, com.chalaktyper.data.AppSettings())
    private var currentConfig: KeyboardLayoutConfig = KeyboardLayoutConfig()
    private var containerWidthProvider: () -> Int = { (parent as? View)?.width ?: resources.displayMetrics.widthPixels }

    private var activeHandle: ResizeHandle? = null
    private var startRawX: Float = 0f
    private var startRawY: Float = 0f
    private var startConfig: KeyboardLayoutConfig = currentConfig

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11.5f * density
        typeface = Typeface.DEFAULT
    }

    fun updateState(
        config: KeyboardLayoutConfig,
        palette: ImePalette,
        containerWidthProvider: () -> Int
    ) {
        this.currentConfig = config
        this.palette = palette
        this.containerWidthProvider = containerWidthProvider
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cornerR = 16f * density
        val inset = 2f * density
        val bounds = RectF(inset, inset, w - inset, h - inset)

        scrimPaint.color = if (palette.isDark) 0x8A0D1017.toInt() else 0x80F2F5FA.toInt()
        canvas.drawRoundRect(bounds, cornerR, cornerR, scrimPaint)

        borderPaint.color = palette.primary
        canvas.drawRoundRect(bounds, cornerR, cornerR, borderPaint)

        handlePaint.color = palette.primary
        val barThickness = 5f * density
        val barLength = 46f * density
        val edgeOffset = 7f * density

        // Top (Height) & Bottom (Lift) handles
        canvas.drawRoundRect(
            w / 2f - barLength / 2f,
            edgeOffset,
            w / 2f + barLength / 2f,
            edgeOffset + barThickness,
            barThickness,
            barThickness,
            handlePaint
        )
        canvas.drawRoundRect(
            w / 2f - barLength / 2f,
            h - edgeOffset - barThickness,
            w / 2f + barLength / 2f,
            h - edgeOffset,
            barThickness,
            barThickness,
            handlePaint
        )

        // Left & Right edge width handles
        canvas.drawRoundRect(
            edgeOffset,
            h / 2f - barLength / 2f,
            edgeOffset + barThickness,
            h / 2f + barLength / 2f,
            barThickness,
            barThickness,
            handlePaint
        )
        canvas.drawRoundRect(
            w - edgeOffset - barThickness,
            h / 2f - barLength / 2f,
            w - edgeOffset,
            h / 2f + barLength / 2f,
            barThickness,
            barThickness,
            handlePaint
        )

        // Center Move Grip Card
        val cardW = minOf(w * 0.72f, 230f * density)
        val cardH = 62f * density
        val cardRect = RectF(
            w / 2f - cardW / 2f,
            h / 2f - cardH / 2f,
            w / 2f + cardW / 2f,
            h / 2f + cardH / 2f
        )
        cardFillPaint.color = palette.cardBackground
        cardBorderPaint.color = if (activeHandle == ResizeHandle.CENTER_MOVE) palette.primary else palette.outlineVariant
        canvas.drawRoundRect(cardRect, 14f * density, 14f * density, cardFillPaint)
        canvas.drawRoundRect(cardRect, 14f * density, 14f * density, cardBorderPaint)

        titlePaint.color = palette.onSurface
        subPaint.color = palette.onSurfaceVariant
        val titleY = cardRect.centerY() - 5f * density
        val subY = cardRect.centerY() + 14f * density
        canvas.drawText("✥  Drag to Move", cardRect.centerX(), titleY, titlePaint)
        val hintText = if (currentConfig.widthPercent < 100) {
            "Edges resize · Center slides anywhere"
        } else {
            "Drag top/sides to resize · Drag up to lift"
        }
        canvas.drawText(hintText, cardRect.centerX(), subY, subPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                activeHandle = resolveHandleAt(event.x, event.y)
                startRawX = event.rawX
                startRawY = event.rawY
                startConfig = currentConfig
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val handle = activeHandle ?: return false
                val updated = KeyboardLayoutMath.applyResizeDrag(
                    start = startConfig,
                    handle = handle,
                    deltaXPx = event.rawX - startRawX,
                    deltaYPx = event.rawY - startRawY,
                    containerWidthPx = containerWidthProvider(),
                    density = density
                )
                if (updated != currentConfig) {
                    currentConfig = updated
                    listener.onDragLayoutPreview(updated)
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (activeHandle != null) {
                    activeHandle = null
                    listener.onDragLayoutCommit(currentConfig)
                    invalidate()
                }
                return true
            }
        }
        return true
    }

    private fun resolveHandleAt(x: Float, y: Float): ResizeHandle {
        val edgeSlop = 32f * density
        val dTop = y
        val dBottom = height - y
        val dLeft = x
        val dRight = width - x

        val minEdge = minOf(dTop, dBottom, dLeft, dRight)
        if (minEdge <= edgeSlop) {
            return when {
                abs(minEdge - dTop) < 0.5f -> ResizeHandle.TOP_HEIGHT
                abs(minEdge - dBottom) < 0.5f -> ResizeHandle.BOTTOM_LIFT
                abs(minEdge - dLeft) < 0.5f -> ResizeHandle.LEFT_WIDTH
                else -> ResizeHandle.RIGHT_WIDTH
            }
        }
        return ResizeHandle.CENTER_MOVE
    }
}
