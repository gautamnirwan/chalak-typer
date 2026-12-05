package com.chalaktyper.ime

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputConnectionHelperTest {

    @Test
    fun `detects password input types accurately`() {
        assertTrue(
            InputConnectionHelper.isProtectedInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        )
        assertTrue(
            InputConnectionHelper.isProtectedInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )
        )
        assertTrue(
            InputConnectionHelper.isProtectedInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        )
        assertTrue(
            InputConnectionHelper.isProtectedInputType(
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            )
        )
        assertFalse(
            InputConnectionHelper.isProtectedInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            )
        )
    }

    @Test
    fun `computes trailing word delete length`() {
        assertEquals(5, InputConnectionHelper.computeTrailingWordDeleteLength("hello world"))
        assertEquals(6, InputConnectionHelper.computeTrailingWordDeleteLength("hello world "))
        assertEquals(5, InputConnectionHelper.computeTrailingWordDeleteLength("hello"))
    }

    @Test
    fun `computes grapheme length for surrogate emojis`() {
        val text = "Hi 🚀"
        assertEquals(2, InputConnectionHelper.computeLastGraphemeLength(text))
    }
}
