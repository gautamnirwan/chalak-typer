package com.chalaktyper.ime

import com.chalaktyper.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutMathTest {

    @Test
    fun `computeDeckPlacement aligns left center and right accurately`() {
        val density = 3f
        val full = KeyboardLayoutMath.computeDeckPlacement(
            containerWidthPx = 1000,
            maxScreenHeightPx = 2200,
            density = density,
            config = KeyboardLayoutConfig()
        )
        assertEquals(1000, full.deckWidthPx)
        assertEquals(0, full.leftMarginPx)
        assertEquals(0, full.bottomOffsetPx)
        assertFalse(full.isFloatingDeck)

        val leftHand = KeyboardLayoutMath.computeDeckPlacement(
            containerWidthPx = 1000,
            maxScreenHeightPx = 2200,
            density = density,
            config = KeyboardLayoutConfig(
                widthPercent = 80,
                horizontalPositionPercent = 0,
                bottomOffsetDp = 20
            )
        )
        assertEquals(800, leftHand.deckWidthPx)
        assertEquals(0, leftHand.leftMarginPx)
        assertEquals(200, leftHand.rightMarginPx)
        assertEquals(60, leftHand.bottomOffsetPx)
        assertTrue(leftHand.isFloatingDeck)

        val rightHand = KeyboardLayoutMath.computeDeckPlacement(
            containerWidthPx = 1000,
            maxScreenHeightPx = 2200,
            density = density,
            config = KeyboardLayoutConfig(
                widthPercent = 80,
                horizontalPositionPercent = 100,
                bottomOffsetDp = 0
            )
        )
        assertEquals(800, rightHand.deckWidthPx)
        assertEquals(200, rightHand.leftMarginPx)
        assertEquals(0, rightHand.rightMarginPx)
        assertTrue(rightHand.isFloatingDeck)
    }

    @Test
    fun `computeDeckPlacement caps vertical lift cleanly on short screens`() {
        val placement = KeyboardLayoutMath.computeDeckPlacement(
            containerWidthPx = 2200,
            maxScreenHeightPx = 600,
            density = 3f,
            config = KeyboardLayoutConfig(bottomOffsetDp = 100)
        )
        assertEquals(210, placement.bottomOffsetPx)
    }

    @Test
    fun `top and bottom edge drags resize height and vertical position within bounds`() {
        val density = 2f
        val start = KeyboardLayoutConfig()

        val taller = KeyboardLayoutMath.applyResizeDrag(
            start = start,
            handle = ResizeHandle.TOP_HEIGHT,
            deltaXPx = 0f,
            deltaYPx = -96f,
            containerWidthPx = 1000,
            density = density
        )
        assertTrue(taller.heightPercent > 100)

        val maxHeight = KeyboardLayoutMath.applyResizeDrag(
            start = start,
            handle = ResizeHandle.TOP_HEIGHT,
            deltaXPx = 0f,
            deltaYPx = -2000f,
            containerWidthPx = 1000,
            density = density
        )
        assertEquals(AppSettings.MAX_HEIGHT_PERCENT, maxHeight.heightPercent)

        val lifted = KeyboardLayoutMath.applyResizeDrag(
            start = start,
            handle = ResizeHandle.BOTTOM_LIFT,
            deltaXPx = 0f,
            deltaYPx = -80f,
            containerWidthPx = 1000,
            density = density
        )
        assertEquals(40, lifted.bottomOffsetDp)
    }

    @Test
    fun `left and right edge drags anchor opposite edge cleanly`() {
        val density = 2f
        val start = KeyboardLayoutConfig(widthPercent = 100, horizontalPositionPercent = 50)

        val pullLeftEdgeIn = KeyboardLayoutMath.applyResizeDrag(
            start = start,
            handle = ResizeHandle.LEFT_WIDTH,
            deltaXPx = 200f,
            deltaYPx = 0f,
            containerWidthPx = 1000,
            density = density
        )
        assertEquals(80, pullLeftEdgeIn.widthPercent)
        assertEquals(100, pullLeftEdgeIn.horizontalPositionPercent)

        val pullRightEdgeIn = KeyboardLayoutMath.applyResizeDrag(
            start = start,
            handle = ResizeHandle.RIGHT_WIDTH,
            deltaXPx = -200f,
            deltaYPx = 0f,
            containerWidthPx = 1000,
            density = density
        )
        assertEquals(80, pullRightEdgeIn.widthPercent)
        assertEquals(0, pullRightEdgeIn.horizontalPositionPercent)
    }

    @Test
    fun `center move shifts horizontally when narrow and vertically always`() {
        val density = 2f
        val narrowLeft = KeyboardLayoutConfig(
            widthPercent = 80,
            horizontalPositionPercent = 0,
            bottomOffsetDp = 10
        )

        val movedRightAndUp = KeyboardLayoutMath.applyResizeDrag(
            start = narrowLeft,
            handle = ResizeHandle.CENTER_MOVE,
            deltaXPx = 100f,
            deltaYPx = -40f,
            containerWidthPx = 1000,
            density = density
        )
        assertEquals(50, movedRightAndUp.horizontalPositionPercent)
        assertEquals(30, movedRightAndUp.bottomOffsetDp)
    }
}
