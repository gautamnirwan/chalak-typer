package com.chalaktyper.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.chalaktyper.R
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.HapticStrength
import kotlin.math.abs

class ChalakKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onCharacterKey(text: String)
        fun onBackspace(deleteWord: Boolean): Boolean
        fun onShiftTap(isDoubleTap: Boolean)
        fun onShiftLongPress()
        fun onSpaceTap()
        fun onCursorSlide(deltaSteps: Int)
        fun onActionKey()
        fun onSwitchMode(mode: KeyboardMode)
    }

    private data class RenderedKey(
        val spec: KeySpec,
        val rect: RectF,
        val isNumberRowKey: Boolean
    )

    var listener: Listener? = null

    private var mode: KeyboardMode = KeyboardMode.ALPHA
    private var shiftState: ShiftState = ShiftState.OFF
    private var settings: AppSettings = AppSettings()
    private var palette: ImePalette = ImePalette.resolve(context, settings)
    private var actionMeta: ActionKeyMeta = KeyboardLayoutModel.resolveActionMeta(null)
    private var renderedKeys: List<RenderedKey> = emptyList()

    private val density = context.resources.displayMetrics.density
    private val keyCornerRadius = 8f * density
    private val keyGapX = 4.5f * density
    private var keyGapY = 6f * density
    private val outerPadX = 5f * density
    private var outerPadTop = 5f * density
    private var outerPadBottom = 10f * density

    private val previewPopup = KeyPreviewPopup(context)
    private val handler = Handler(Looper.getMainLooper())

    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var pressedKey: RenderedKey? = null
    private var longPressHandled: Boolean = false
    private var isSpaceSliding: Boolean = false
    private var spaceSlideOriginX: Float = 0f
    private var spaceSlideAccumulatedPx: Float = 0f
    private var lastShiftTapTimeMs: Long = 0L
    private var backspaceRepeatTicks: Int = 0
    private var isBackspaceRepeating: Boolean = false

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 18.5f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val numberLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
        typeface = Typeface.create("monospace", Typeface.BOLD)
    }
    private val smallLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = 9.5f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val spaceSubLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val iconBackspace: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_backspace)?.mutate()
    private val iconShiftOff: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_shift_off)?.mutate()
    private val iconShiftOn: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_shift_on)?.mutate()
    private val iconShiftLocked: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_shift_locked)?.mutate()
    private val iconEmoji: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_emoji)?.mutate()
    private val iconEnter: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_enter)?.mutate()
    private val iconSend: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_send)?.mutate()
    private val iconSearch: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_search)?.mutate()
    private val iconCheck: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_check)?.mutate()

    private val longPressRunnable = Runnable {
        val key = pressedKey ?: return@Runnable
        when (key.spec.type) {
            KeyType.BACKSPACE -> {
                longPressHandled = true
                backspaceRepeatTicks = 0
                startBackspaceRepeat()
            }
            KeyType.SHIFT -> {
                longPressHandled = true
                performFeedback(isStrong = true)
                listener?.onShiftLongPress()
            }
            KeyType.CHARACTER -> {
                if (key.spec.alternates.isNotEmpty()) {
                    longPressHandled = true
                    performFeedback(isStrong = true)
                    previewPopup.showAlternates(this, key.rect, key.spec.alternates)
                }
            }
            else -> Unit
        }
    }

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            val key = pressedKey
            if (key == null || key.spec.type != KeyType.BACKSPACE || !isBackspaceRepeating) {
                stopBackspaceRepeat(cancelMotor = true)
                return
            }
            backspaceRepeatTicks++
            val deleteWord = backspaceRepeatTicks >= 16
            val didDelete = listener?.onBackspace(deleteWord = deleteWord) ?: false
            if (!didDelete) {
                stopBackspaceRepeat(cancelMotor = true)
                return
            }
            performFeedback(isStrong = false, isRepeatTick = true)
            handler.postDelayed(this, if (deleteWord) 85L else 55L)
        }
    }

    fun updateState(
        mode: KeyboardMode,
        shiftState: ShiftState,
        settings: AppSettings,
        palette: ImePalette,
        actionMeta: ActionKeyMeta
    ) {
        val heightChanged = this.settings.keyboardHeight != settings.keyboardHeight ||
            this.settings.keyboardHeightPercent != settings.keyboardHeightPercent ||
            this.settings.keyboardWidthPercent != settings.keyboardWidthPercent ||
            this.settings.showNumbersRow != settings.showNumbersRow ||
            this.mode != mode
        this.mode = mode
        this.shiftState = shiftState
        this.settings = settings
        this.palette = palette
        this.actionMeta = actionMeta

        val scale = heightScale()
        val fontScale = (0.86f + 0.14f * scale).coerceIn(0.84f, 1.15f)
        keyGapY = (6f * scale).coerceIn(4.5f, 8f) * density
        outerPadTop = (5f * scale).coerceIn(4f, 8f) * density
        outerPadBottom = (10f * scale).coerceIn(7f, 14f) * density
        labelPaint.textSize = 18.5f * fontScale * density
        numberLabelPaint.textSize = 13f * fontScale * density
        smallLabelPaint.textSize = 13f * fontScale * density
        spaceSubLabelPaint.textSize = 12f * fontScale * density

        previewPopup.setPalette(palette)

        if (heightChanged) {
            requestLayout()
        }
        rebuildKeyRects(width, computeTotalHeightPx())
        invalidate()
    }

    fun currentKeyboardHeightPx(): Int = computeTotalHeightPx()

    private fun heightScale(): Float =
        settings.keyboardHeightPercent.coerceIn(
            AppSettings.MIN_HEIGHT_PERCENT,
            AppSettings.MAX_HEIGHT_PERCENT
        ) / 100f

    private fun numberRowHeightPx(): Float =
        (34f * heightScale()).coerceIn(26f, 46f) * density

    private fun standardKeyHeightPx(): Float =
        (46f * heightScale()).coerceIn(34f, 64f) * density

    private fun computeTotalHeightPx(): Int {
        val hasCompactNumberRow = (mode == KeyboardMode.ALPHA && settings.showNumbersRow) ||
            mode == KeyboardMode.SYMBOLS_1
        val totalRows = when (mode) {
            KeyboardMode.ALPHA -> if (settings.showNumbersRow) 5 else 4
            KeyboardMode.SYMBOLS_1, KeyboardMode.SYMBOLS_2 -> 4
            KeyboardMode.EMOJI, KeyboardMode.CLIPBOARD -> 4
        }
        val standardRows = if (hasCompactNumberRow) totalRows - 1 else totalRows
        val keysTotal = (if (hasCompactNumberRow) numberRowHeightPx() else 0f) +
            (standardRows * standardKeyHeightPx())
        val rowGapTotal = (totalRows - 1).coerceAtLeast(0) * keyGapY
        return (outerPadTop + outerPadBottom + keysTotal + rowGapTotal).toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, computeTotalHeightPx())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildKeyRects(w, h)
    }

    private fun rebuildKeyRects(viewWidth: Int, viewHeight: Int) {
        if (viewWidth <= 0 || viewHeight <= 0) {
            renderedKeys = emptyList()
            return
        }
        val rows = KeyboardLayoutModel.buildRows(
            mode = mode,
            shiftState = shiftState,
            showNumbersRow = settings.showNumbersRow,
            actionMeta = actionMeta
        )
        if (rows.isEmpty()) {
            renderedKeys = emptyList()
            return
        }

        val hasCompactNumberRow = (mode == KeyboardMode.ALPHA && settings.showNumbersRow) ||
            mode == KeyboardMode.SYMBOLS_1
        val usableWidth = (viewWidth - outerPadX * 2f).coerceAtLeast(1f)
        val usableHeight = (viewHeight - outerPadTop - outerPadBottom - (rows.size - 1) * keyGapY).coerceAtLeast(1f)
        val firstRowWeight = if (hasCompactNumberRow) numberRowHeightPx() else standardKeyHeightPx()
        val otherRowWeight = standardKeyHeightPx()
        val totalWeightY = firstRowWeight + (rows.size - 1) * otherRowWeight

        val result = ArrayList<RenderedKey>(48)
        var currentY = outerPadTop
        rows.forEachIndexed { rowIndex, row ->
            val isNumRow = hasCompactNumberRow && rowIndex == 0
            val rowHeight = usableHeight * ((if (isNumRow) firstRowWeight else otherRowWeight) / totalWeightY)
            val bottom = currentY + rowHeight

            val totalWeight = row.keys.sumOf { it.weight.toDouble() }.toFloat() +
                (row.horizontalInsetWeight * 2f)
            val totalGapWidth = (row.keys.size - 1).coerceAtLeast(0) * keyGapX
            val unitWidth = ((usableWidth - totalGapWidth) / totalWeight).coerceAtLeast(1f)
            var currentX = outerPadX + (row.horizontalInsetWeight * unitWidth)

            row.keys.forEach { key ->
                val keyWidth = key.weight * unitWidth
                result += RenderedKey(
                    spec = key,
                    rect = RectF(currentX, currentY, currentX + keyWidth, bottom),
                    isNumberRowKey = isNumRow
                )
                currentX += keyWidth + keyGapX
            }
            currentY = bottom + keyGapY
        }
        renderedKeys = result
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        bgPaint.color = palette.deckBackground
        keyShadowPaint.color = palette.keyShadow
        keyBorderPaint.color = palette.keyBorder

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        for (item in renderedKeys) {
            val isPressed = pressedKey?.spec?.id == item.spec.id
            val rect = item.rect
            val spec = item.spec

            val shadowRect = RectF(rect.left, rect.top + 1.5f * density, rect.right, rect.bottom + 1.5f * density)
            canvas.drawRoundRect(shadowRect, keyCornerRadius, keyCornerRadius, keyShadowPaint)

            val fillColor = when {
                isPressed && spec.type == KeyType.CHARACTER -> palette.primary
                isPressed -> palette.keyPressedFill
                spec.type == KeyType.ACTION && actionMeta.isAccent -> palette.primary
                spec.type == KeyType.SHIFT && shiftState != ShiftState.OFF -> palette.primary
                item.isNumberRowKey -> palette.keyNumberFill
                spec.type == KeyType.CHARACTER || spec.type == KeyType.SPACE -> palette.keyAlphaFill
                else -> palette.keyFuncFill
            }
            keyFillPaint.color = fillColor
            canvas.drawRoundRect(rect, keyCornerRadius, keyCornerRadius, keyFillPaint)

            // Crisp 1dp outline matching Liquid Glass keycaps
            val showBorder = !(spec.type == KeyType.ACTION && actionMeta.isAccent) &&
                !(spec.type == KeyType.SHIFT && shiftState != ShiftState.OFF)
            if (showBorder) {
                canvas.drawRoundRect(rect, keyCornerRadius, keyCornerRadius, keyBorderPaint)
            }

            drawKeyContent(canvas, item, isPressed)
        }
    }

    private fun drawKeyContent(canvas: Canvas, item: RenderedKey, isPressed: Boolean) {
        val rect = item.rect
        val spec = item.spec
        val centerX = rect.centerX()
        val centerY = rect.centerY()

        when (spec.type) {
            KeyType.BACKSPACE -> drawCenteredDrawable(canvas, iconBackspace, rect, 20f * density, palette.onSurfaceVariant)
            KeyType.SHIFT -> {
                val shiftDrawable = when (shiftState) {
                    ShiftState.OFF -> iconShiftOff
                    ShiftState.SINGLE -> iconShiftOn
                    ShiftState.CAPS_LOCK -> iconShiftLocked
                }
                val tint = if (shiftState == ShiftState.OFF) palette.onSurfaceVariant else palette.onPrimary
                drawCenteredDrawable(canvas, shiftDrawable, rect, 20f * density, tint)
            }
            KeyType.EMOJI_TOGGLE -> drawCenteredDrawable(canvas, iconEmoji, rect, 19f * density, palette.onSurfaceVariant)
            KeyType.ACTION -> {
                val actionDrawable = when (actionMeta.imeAction) {
                    EditorInfo.IME_ACTION_SEND -> iconSend
                    EditorInfo.IME_ACTION_SEARCH -> iconSearch
                    EditorInfo.IME_ACTION_DONE -> iconCheck
                    else -> iconEnter
                }
                val tint = if (actionMeta.isAccent) palette.onPrimary else palette.onSurface
                drawCenteredDrawable(canvas, actionDrawable, rect, 20f * density, tint)
            }
            KeyType.SPACE -> {
                val spaceText = when {
                    isSpaceSliding -> "◀  Move Cursor  ▶"
                    settings.autoTranslateMode -> "🌐 Auto • ${settings.targetLanguage}"
                    else -> "Chalak Typer • English"
                }
                spaceSubLabelPaint.color = if (settings.autoTranslateMode || isSpaceSliding) {
                    palette.primary
                } else {
                    palette.onSurfaceVariant
                }
                val textY = centerY - ((spaceSubLabelPaint.descent() + spaceSubLabelPaint.ascent()) / 2f)
                canvas.drawText(spaceText, centerX, textY, spaceSubLabelPaint)
            }
            KeyType.SWITCH_SYMBOLS, KeyType.SWITCH_ALPHA, KeyType.SWITCH_SYMBOLS_MORE -> {
                smallLabelPaint.color = palette.onSurfaceVariant
                val textY = centerY - ((smallLabelPaint.descent() + smallLabelPaint.ascent()) / 2f)
                canvas.drawText(spec.primaryLabel, centerX, textY, smallLabelPaint)
            }
            KeyType.CHARACTER -> {
                if (item.isNumberRowKey) {
                    numberLabelPaint.color = if (isPressed) palette.onPrimary else palette.onSurfaceVariant
                    val textY = centerY - ((numberLabelPaint.descent() + numberLabelPaint.ascent()) / 2f)
                    canvas.drawText(spec.primaryLabel, centerX, textY, numberLabelPaint)
                } else {
                    labelPaint.color = if (isPressed) palette.onPrimary else palette.onSurface
                    val textY = centerY - ((labelPaint.descent() + labelPaint.ascent()) / 2f)
                    canvas.drawText(spec.primaryLabel, centerX, textY, labelPaint)

                    val hint = spec.secondaryHint
                    if (!hint.isNullOrEmpty()) {
                        hintPaint.color = if (isPressed) palette.onPrimary else palette.outline
                        canvas.drawText(
                            hint,
                            rect.right - (4.5f * density),
                            rect.top + (11f * density),
                            hintPaint
                        )
                    }
                }
            }
        }
    }

    private fun drawCenteredDrawable(
        canvas: Canvas,
        drawable: Drawable?,
        rect: RectF,
        iconSizePx: Float,
        tintColor: Int
    ) {
        drawable ?: return
        drawable.setTint(tintColor)
        val half = (iconSizePx / 2f).toInt()
        val cx = rect.centerX().toInt()
        val cy = rect.centerY().toInt()
        drawable.setBounds(cx - half, cy - half, cx + half, cy + half)
        drawable.draw(canvas)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                handlePointerDown(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val pointerIndex = event.actionIndex
                if (pressedKey != null && !longPressHandled && !isSpaceSliding) {
                    commitPressedKey(pressedKey!!)
                }
                clearPendingCallbacks()
                activePointerId = event.getPointerId(pointerIndex)
                handlePointerDown(event.getX(pointerIndex), event.getY(pointerIndex))
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) return true
                handlePointerMove(event.getX(pointerIndex), event.getY(pointerIndex))
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.actionIndex
                val pointerId = event.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    handlePointerUp()
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                handlePointerUp()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(x: Float, y: Float) {
        clearPendingCallbacks()
        longPressHandled = false
        isSpaceSliding = false
        val key = findKeyAt(x, y) ?: return
        pressedKey = key
        performFeedback(isStrong = false)

        if (key.spec.type == KeyType.CHARACTER && settings.keyPreviewPopup) {
            previewPopup.showKeyPreview(this, key.rect, key.spec.primaryLabel)
        }

        if (key.spec.type == KeyType.SPACE) {
            spaceSlideOriginX = x
            spaceSlideAccumulatedPx = 0f
        }

        val supportsLongPress = key.spec.type == KeyType.BACKSPACE ||
            key.spec.type == KeyType.SHIFT ||
            (key.spec.type == KeyType.CHARACTER && key.spec.alternates.isNotEmpty())
        if (supportsLongPress) {
            handler.postDelayed(longPressRunnable, 380L)
        }
        invalidate()
    }

    private fun handlePointerMove(x: Float, y: Float) {
        val current = pressedKey ?: return

        if (previewPopup.isShowingAlternates()) {
            previewPopup.updateAlternateSelection(x)
            return
        }

        if (current.spec.type == KeyType.SPACE) {
            val deltaX = x - spaceSlideOriginX
            if (!isSpaceSliding && abs(deltaX) > 16f * density) {
                isSpaceSliding = true
                spaceSlideAccumulatedPx = 0f
                spaceSlideOriginX = x
                invalidate()
                return
            }
            if (isSpaceSliding) {
                spaceSlideAccumulatedPx += (x - spaceSlideOriginX)
                spaceSlideOriginX = x
                val stepThreshold = 14f * density
                val steps = (spaceSlideAccumulatedPx / stepThreshold).toInt()
                if (steps != 0) {
                    spaceSlideAccumulatedPx -= steps * stepThreshold
                    performFeedback(isStrong = false)
                    listener?.onCursorSlide(steps)
                }
                return
            }
        }

        if (!longPressHandled && (current.spec.type == KeyType.CHARACTER || current.spec.type == KeyType.BACKSPACE)) {
            val hovered = findKeyAt(x, y)
            if (current.spec.type == KeyType.BACKSPACE && (hovered == null || hovered.spec.type != KeyType.BACKSPACE)) {
                stopBackspaceRepeat(cancelMotor = isBackspaceRepeating)
                return
            }
            if (current.spec.type == KeyType.CHARACTER && hovered != null && hovered.spec.id != current.spec.id && hovered.spec.type == KeyType.CHARACTER) {
                clearPendingCallbacks()
                pressedKey = hovered
                if (settings.keyPreviewPopup) {
                    previewPopup.showKeyPreview(this, hovered.rect, hovered.spec.primaryLabel)
                }
                if (hovered.spec.alternates.isNotEmpty()) {
                    handler.postDelayed(longPressRunnable, 380L)
                }
                invalidate()
            }
        }
    }

    private fun handlePointerUp() {
        val key = pressedKey
        val wasRepeating = isBackspaceRepeating
        clearPendingCallbacks()
        if (wasRepeating) {
            stopBackspaceRepeat(cancelMotor = true)
        }

        if (previewPopup.isShowingAlternates()) {
            val chosen = previewPopup.consumeSelectedAlternate()
            if (!chosen.isNullOrEmpty()) {
                listener?.onCharacterKey(chosen)
            }
        } else if (key != null && !longPressHandled && !isSpaceSliding) {
            commitPressedKey(key)
        }

        previewPopup.dismissAll()
        pressedKey = null
        longPressHandled = false
        isSpaceSliding = false
        invalidate()
    }

    private fun commitPressedKey(key: RenderedKey) {
        when (key.spec.type) {
            KeyType.CHARACTER -> listener?.onCharacterKey(key.spec.primaryLabel)
            KeyType.BACKSPACE -> listener?.onBackspace(deleteWord = false)
            KeyType.SHIFT -> {
                val now = System.currentTimeMillis()
                val isDoubleTap = (now - lastShiftTapTimeMs) <= 340L
                lastShiftTapTimeMs = if (isDoubleTap) 0L else now
                listener?.onShiftTap(isDoubleTap = isDoubleTap)
            }
            KeyType.SPACE -> listener?.onSpaceTap()
            KeyType.ACTION -> listener?.onActionKey()
            KeyType.SWITCH_SYMBOLS -> listener?.onSwitchMode(KeyboardMode.SYMBOLS_1)
            KeyType.SWITCH_SYMBOLS_MORE -> listener?.onSwitchMode(KeyboardMode.SYMBOLS_2)
            KeyType.SWITCH_ALPHA -> listener?.onSwitchMode(KeyboardMode.ALPHA)
            KeyType.EMOJI_TOGGLE -> listener?.onSwitchMode(KeyboardMode.EMOJI)
        }
    }

    private fun startBackspaceRepeat() {
        val didDelete = listener?.onBackspace(deleteWord = false) ?: false
        if (!didDelete) {
            stopBackspaceRepeat(cancelMotor = true)
            return
        }
        isBackspaceRepeating = true
        performFeedback(isStrong = false, isRepeatTick = true)
        handler.postDelayed(backspaceRepeatRunnable, 55L)
    }

    private fun stopBackspaceRepeat(cancelMotor: Boolean) {
        handler.removeCallbacks(backspaceRepeatRunnable)
        isBackspaceRepeating = false
        backspaceRepeatTicks = 0
        if (cancelMotor) {
            cancelVibrator()
        }
    }

    private fun findKeyAt(x: Float, y: Float): RenderedKey? {
        renderedKeys.firstOrNull { it.rect.contains(x, y) }?.let { return it }

        var best: RenderedKey? = null
        var bestDist = Float.MAX_VALUE
        for (item in renderedKeys) {
            if (y >= item.rect.top - keyGapY && y <= item.rect.bottom + keyGapY) {
                val dx = when {
                    x < item.rect.left -> item.rect.left - x
                    x > item.rect.right -> x - item.rect.right
                    else -> 0f
                }
                val dy = when {
                    y < item.rect.top -> item.rect.top - y
                    y > item.rect.bottom -> y - item.rect.bottom
                    else -> 0f
                }
                val dist = dx * dx + dy * dy
                if (dist < bestDist) {
                    bestDist = dist
                    best = item
                }
            }
        }
        return best
    }

    private fun performFeedback(isStrong: Boolean, isRepeatTick: Boolean = false) {
        val strength = settings.hapticStrength
        if (strength != HapticStrength.OFF) {
            val baseDuration = if (isStrong) strength.durationMs + 10L else strength.durationMs
            val duration = if (isRepeatTick) baseDuration.coerceAtMost(10L) else baseDuration
            val baseAmp = if (isStrong) (strength.amplitude + 35).coerceAtMost(255) else strength.amplitude
            val amplitude = if (isRepeatTick) (baseAmp * 0.7f).toInt().coerceAtLeast(30) else baseAmp
            runCatching {
                vibrator?.let { vib ->
                    if (vib.hasVibrator()) {
                        vib.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                    }
                }
            }
        }
        if (settings.keyPressSound && !isRepeatTick) {
            runCatching {
                audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.55f)
            }
        }
    }

    private fun cancelVibrator() {
        runCatching { vibrator?.cancel() }
    }

    private fun clearPendingCallbacks() {
        handler.removeCallbacks(longPressRunnable)
        handler.removeCallbacks(backspaceRepeatRunnable)
    }

    fun cancelInteractions() {
        resetTouchState()
    }

    private fun resetTouchState() {
        val wasRepeating = isBackspaceRepeating
        clearPendingCallbacks()
        isBackspaceRepeating = false
        backspaceRepeatTicks = 0
        if (wasRepeating) {
            cancelVibrator()
        }
        previewPopup.dismissAll()
        pressedKey = null
        longPressHandled = false
        isSpaceSliding = false
        activePointerId = MotionEvent.INVALID_POINTER_ID
        invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            resetTouchState()
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) {
            resetTouchState()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        resetTouchState()
        cancelVibrator()
    }
}
