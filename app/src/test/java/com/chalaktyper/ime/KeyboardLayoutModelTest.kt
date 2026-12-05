package com.chalaktyper.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutModelTest {

    private val defaultAction = ActionKeyMeta(
        label = "Send",
        iconRes = 0,
        imeAction = 4,
        isAccent = true
    )

    @Test
    fun `alpha layout includes number row when enabled`() {
        val withNumbers = KeyboardLayoutModel.buildRows(
            mode = KeyboardMode.ALPHA,
            shiftState = ShiftState.OFF,
            showNumbersRow = true,
            actionMeta = defaultAction
        )
        val withoutNumbers = KeyboardLayoutModel.buildRows(
            mode = KeyboardMode.ALPHA,
            shiftState = ShiftState.OFF,
            showNumbersRow = false,
            actionMeta = defaultAction
        )

        assertEquals(5, withNumbers.size)
        assertEquals("1", withNumbers[0].keys.first().primaryLabel)
        assertEquals(4, withoutNumbers.size)
        assertEquals("q", withoutNumbers[0].keys.first().primaryLabel)
        assertEquals("1", withoutNumbers[0].keys.first().secondaryHint)
    }

    @Test
    fun `shift and caps lock uppercase letters`() {
        val upperRows = KeyboardLayoutModel.buildRows(
            mode = KeyboardMode.ALPHA,
            shiftState = ShiftState.SINGLE,
            showNumbersRow = false,
            actionMeta = defaultAction
        )
        assertEquals("Q", upperRows[0].keys.first().primaryLabel)
        assertTrue(upperRows[0].keys[2].alternates.contains("É"))
    }

    @Test
    fun `symbols pages expose distinct symbol sets`() {
        val sym1 = KeyboardLayoutModel.buildRows(
            mode = KeyboardMode.SYMBOLS_1,
            shiftState = ShiftState.OFF,
            showNumbersRow = false,
            actionMeta = defaultAction
        )
        val sym2 = KeyboardLayoutModel.buildRows(
            mode = KeyboardMode.SYMBOLS_2,
            shiftState = ShiftState.OFF,
            showNumbersRow = false,
            actionMeta = defaultAction
        )

        assertEquals("@", sym1[1].keys.first().primaryLabel)
        assertEquals("~", sym2[0].keys.first().primaryLabel)
        assertFalse(sym1 == sym2)
    }
}
