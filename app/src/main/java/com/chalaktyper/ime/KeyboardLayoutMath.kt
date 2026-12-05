package com.chalaktyper.ime

import com.chalaktyper.data.AppSettings
import kotlin.math.roundToInt

data class KeyboardLayoutConfig(
    val heightPercent: Int = AppSettings.DEFAULT_HEIGHT_PERCENT,
    val widthPercent: Int = AppSettings.DEFAULT_WIDTH_PERCENT,
    val horizontalPositionPercent: Int = AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT,
    val bottomOffsetDp: Int = AppSettings.DEFAULT_BOTTOM_OFFSET_DP
) {
    val isFloatingDeck: Boolean
        get() = widthPercent < AppSettings.MAX_WIDTH_PERCENT || bottomOffsetDp > 0

    fun clamped(): KeyboardLayoutConfig = KeyboardLayoutConfig(
        heightPercent = heightPercent.coerceIn(AppSettings.MIN_HEIGHT_PERCENT, AppSettings.MAX_HEIGHT_PERCENT),
        widthPercent = widthPercent.coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT),
        horizontalPositionPercent = horizontalPositionPercent.coerceIn(0, 100),
        bottomOffsetDp = bottomOffsetDp.coerceIn(0, AppSettings.MAX_BOTTOM_OFFSET_DP)
    )

    companion object {
        fun fromSettings(settings: AppSettings): KeyboardLayoutConfig = KeyboardLayoutConfig(
            heightPercent = settings.keyboardHeightPercent,
            widthPercent = settings.keyboardWidthPercent,
            horizontalPositionPercent = settings.keyboardHorizontalPositionPercent,
            bottomOffsetDp = settings.keyboardBottomOffsetDp
        ).clamped()
    }
}

data class DeckPlacementPx(
    val deckWidthPx: Int,
    val leftMarginPx: Int,
    val rightMarginPx: Int,
    val bottomOffsetPx: Int,
    val isFloatingDeck: Boolean
)

enum class ResizeHandle {
    CENTER_MOVE,
    TOP_HEIGHT,
    BOTTOM_LIFT,
    LEFT_WIDTH,
    RIGHT_WIDTH
}

/**
 * Deterministic layout math for keyboard scaling (width/height), horizontal positioning (left/center/right),
 * vertical bottom lift, and edge-anchored interactive drag gestures.
 */
object KeyboardLayoutMath {

    fun computeDeckPlacement(
        containerWidthPx: Int,
        maxScreenHeightPx: Int,
        density: Float,
        config: KeyboardLayoutConfig
    ): DeckPlacementPx {
        val safeWidth = containerWidthPx.coerceAtLeast(1)
        val clamped = config.clamped()
        val deckWidthPx = (safeWidth * (clamped.widthPercent / 100f))
            .roundToInt()
            .coerceIn(1, safeWidth)
        val slackPx = (safeWidth - deckWidthPx).coerceAtLeast(0)
        val leftMarginPx = (slackPx * (clamped.horizontalPositionPercent / 100f))
            .roundToInt()
            .coerceIn(0, slackPx)
        val rightMarginPx = (slackPx - leftMarginPx).coerceAtLeast(0)

        val maxLiftPx = if (maxScreenHeightPx > 0) {
            minOf((AppSettings.MAX_BOTTOM_OFFSET_DP * density).roundToInt(), (maxScreenHeightPx * 0.35f).roundToInt())
        } else {
            (AppSettings.MAX_BOTTOM_OFFSET_DP * density).roundToInt()
        }
        val bottomOffsetPx = (clamped.bottomOffsetDp * density)
            .roundToInt()
            .coerceIn(0, maxLiftPx.coerceAtLeast(0))

        return DeckPlacementPx(
            deckWidthPx = deckWidthPx,
            leftMarginPx = leftMarginPx,
            rightMarginPx = rightMarginPx,
            bottomOffsetPx = bottomOffsetPx,
            isFloatingDeck = clamped.isFloatingDeck
        )
    }

    fun applyResizeDrag(
        start: KeyboardLayoutConfig,
        handle: ResizeHandle,
        deltaXPx: Float,
        deltaYPx: Float,
        containerWidthPx: Int,
        density: Float
    ): KeyboardLayoutConfig {
        val safeWidth = containerWidthPx.coerceAtLeast(1).toFloat()
        val safeDensity = density.coerceAtLeast(1f)
        val base = start.clamped()

        return when (handle) {
            ResizeHandle.TOP_HEIGHT -> {
                val deltaPct = (-deltaYPx / (2.4f * safeDensity)).roundToInt()
                base.copy(heightPercent = base.heightPercent + deltaPct).clamped()
            }

            ResizeHandle.BOTTOM_LIFT -> {
                val deltaDp = (-deltaYPx / safeDensity).roundToInt()
                base.copy(bottomOffsetDp = base.bottomOffsetDp + deltaDp).clamped()
            }

            ResizeHandle.CENTER_MOVE -> {
                val deltaDp = (-deltaYPx / safeDensity).roundToInt()
                val slackPx = safeWidth * (1f - base.widthPercent / 100f)
                val newHoriz = if (slackPx >= safeDensity) {
                    base.horizontalPositionPercent + ((deltaXPx / slackPx) * 100f).roundToInt()
                } else {
                    base.horizontalPositionPercent
                }
                base.copy(
                    horizontalPositionPercent = newHoriz,
                    bottomOffsetDp = base.bottomOffsetDp + deltaDp
                ).clamped()
            }

            ResizeHandle.LEFT_WIDTH -> {
                // Dragging left edge right narrows width while keeping the right edge anchored
                val startDeckW = safeWidth * (base.widthPercent / 100f)
                val startSlack = (safeWidth - startDeckW).coerceAtLeast(0f)
                val startLeft = startSlack * (base.horizontalPositionPercent / 100f)
                val startRight = startLeft + startDeckW

                val targetW = (startDeckW - deltaXPx).coerceIn(
                    safeWidth * (AppSettings.MIN_WIDTH_PERCENT / 100f),
                    safeWidth
                )
                val newWidthPct = ((targetW / safeWidth) * 100f).roundToInt()
                    .coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT)
                val finalDeckW = safeWidth * (newWidthPct / 100f)
                val newSlack = (safeWidth - finalDeckW).coerceAtLeast(0f)
                val newHoriz = if (newSlack >= 1f) {
                    (((startRight - finalDeckW).coerceIn(0f, newSlack) / newSlack) * 100f).roundToInt()
                } else {
                    AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT
                }
                base.copy(
                    widthPercent = newWidthPct,
                    horizontalPositionPercent = newHoriz
                ).clamped()
            }

            ResizeHandle.RIGHT_WIDTH -> {
                // Dragging right edge left narrows width while keeping the left edge anchored
                val startDeckW = safeWidth * (base.widthPercent / 100f)
                val startSlack = (safeWidth - startDeckW).coerceAtLeast(0f)
                val startLeft = startSlack * (base.horizontalPositionPercent / 100f)

                val targetW = (startDeckW + deltaXPx).coerceIn(
                    safeWidth * (AppSettings.MIN_WIDTH_PERCENT / 100f),
                    safeWidth
                )
                val newWidthPct = ((targetW / safeWidth) * 100f).roundToInt()
                    .coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT)
                val finalDeckW = safeWidth * (newWidthPct / 100f)
                val newSlack = (safeWidth - finalDeckW).coerceAtLeast(0f)
                val newHoriz = if (newSlack >= 1f) {
                    ((startLeft.coerceIn(0f, newSlack) / newSlack) * 100f).roundToInt()
                } else {
                    AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT
                }
                base.copy(
                    widthPercent = newWidthPct,
                    horizontalPositionPercent = newHoriz
                ).clamped()
            }
        }
    }
}
