package com.chalaktyper.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import java.text.BreakIterator

sealed interface TextSnapshot {
    val text: String

    data class Selection(override val text: String) : TextSnapshot
    data class Surrounding(
        val before: String,
        val after: String,
        override val text: String = before + after
    ) : TextSnapshot
}

data class UndoSnapshot(
    val originalText: String,
    val replacementText: String
)

object InputConnectionHelper {

    private const val MAX_BEFORE_CHARS = 2500
    private const val MAX_AFTER_CHARS = 1500

    /**
     * Prevents extracting or sending sensitive password/PIN inputs to cloud AI APIs.
     */
    fun isProtectedField(editorInfo: EditorInfo?): Boolean {
        if (editorInfo == null) return false
        return isProtectedInputType(editorInfo.inputType)
    }

    fun isProtectedInputType(inputType: Int): Boolean {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    fun captureTextForAi(ic: InputConnection?): TextSnapshot? {
        if (ic == null) return null
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            return TextSnapshot.Selection(selected)
        }

        val before = ic.getTextBeforeCursor(MAX_BEFORE_CHARS, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(MAX_AFTER_CHARS, 0)?.toString().orEmpty()
        val combined = before + after
        if (combined.isBlank()) return null

        return TextSnapshot.Surrounding(
            before = before,
            after = after,
            text = combined
        )
    }

    fun replaceWithAiResult(
        ic: InputConnection?,
        snapshot: TextSnapshot,
        replacement: String
    ): UndoSnapshot? {
        if (ic == null) return null

        ic.beginBatchEdit()
        return try {
            when (snapshot) {
                is TextSnapshot.Selection -> {
                    val currentSelection = ic.getSelectedText(0)?.toString()
                    if (currentSelection == snapshot.text) {
                        ic.commitText(replacement, 1)
                        UndoSnapshot(originalText = snapshot.text, replacementText = replacement)
                    } else {
                        // Selection changed while waiting; fallback to inserting at cursor
                        ic.commitText(replacement, 1)
                        UndoSnapshot(originalText = "", replacementText = replacement)
                    }
                }
                is TextSnapshot.Surrounding -> {
                    val currentBefore = ic.getTextBeforeCursor(MAX_BEFORE_CHARS, 0)?.toString().orEmpty()
                    val currentAfter = ic.getTextAfterCursor(MAX_AFTER_CHARS, 0)?.toString().orEmpty()
                    val beforeDeleteLen = if (currentBefore == snapshot.before) {
                        snapshot.before.length
                    } else {
                        currentBefore.length
                    }
                    val afterDeleteLen = if (currentAfter == snapshot.after) {
                        snapshot.after.length
                    } else {
                        currentAfter.length
                    }
                    ic.deleteSurroundingText(beforeDeleteLen, afterDeleteLen)
                    ic.commitText(replacement, 1)
                    UndoSnapshot(
                        originalText = currentBefore + currentAfter,
                        replacementText = replacement
                    )
                }
            }
        } finally {
            ic.endBatchEdit()
        }
    }

    fun commitTextAtCursor(ic: InputConnection?, text: String): UndoSnapshot? {
        if (ic == null || text.isEmpty()) return null
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        ic.beginBatchEdit()
        try {
            ic.commitText(text, 1)
        } finally {
            ic.endBatchEdit()
        }
        return UndoSnapshot(originalText = selected, replacementText = text)
    }

    fun undoAiReplacement(ic: InputConnection?, undo: UndoSnapshot): Boolean {
        if (ic == null) return false
        val before = ic.getTextBeforeCursor(undo.replacementText.length + 16, 0)?.toString().orEmpty()
        if (!before.endsWith(undo.replacementText)) {
            return false
        }
        ic.beginBatchEdit()
        try {
            ic.deleteSurroundingText(undo.replacementText.length, 0)
            if (undo.originalText.isNotEmpty()) {
                ic.commitText(undo.originalText, 1)
            }
        } finally {
            ic.endBatchEdit()
        }
        return true
    }

    fun performSmartBackspace(ic: InputConnection?, deleteWord: Boolean) {
        if (ic == null) return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }

        if (deleteWord) {
            val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            if (before.isEmpty()) return
            val deleteCount = computeTrailingWordDeleteLength(before)
            if (deleteCount > 0) {
                ic.deleteSurroundingText(deleteCount, 0)
            }
            return
        }

        val before = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val graphemeLength = computeLastGraphemeLength(before)
        if (graphemeLength > 0) {
            ic.deleteSurroundingText(graphemeLength, 0)
        } else {
            ic.deleteSurroundingTextInCodePoints(1, 0)
        }
    }

    fun computeLastGraphemeLength(text: String): Int {
        if (text.isEmpty()) return 0
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val end = iterator.last()
        val prev = iterator.previous()
        return if (prev != BreakIterator.DONE && end > prev) {
            end - prev
        } else {
            1
        }
    }

    fun computeTrailingWordDeleteLength(text: String): Int {
        if (text.isEmpty()) return 0
        var index = text.length
        while (index > 0 && text[index - 1].isWhitespace()) {
            index--
        }
        while (index > 0 && !text[index - 1].isWhitespace()) {
            index--
        }
        return (text.length - index).coerceAtLeast(1)
    }

    fun moveCursorHorizontal(ic: InputConnection?, stepsRight: Int) {
        if (ic == null || stepsRight == 0) return
        if (stepsRight < 0) {
            val before = ic.getTextBeforeCursor((-stepsRight).coerceAtMost(32), 0)?.toString().orEmpty()
            if (before.isEmpty()) return
            var moved = 0
            var remaining = -stepsRight
            var slice = before
            while (remaining > 0 && slice.isNotEmpty()) {
                val len = computeLastGraphemeLength(slice)
                moved += len
                slice = slice.dropLast(len)
                remaining--
            }
            if (moved > 0) {
                // Move cursor left via selection boundaries if extracted text is available,
                // otherwise commit nothing and use key events cleanly from service
                val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
                if (extracted != null && extracted.selectionStart >= 0) {
                    val target = (extracted.selectionStart - moved).coerceAtLeast(0)
                    ic.setSelection(target, target)
                }
            }
        } else {
            val after = ic.getTextAfterCursor(stepsRight.coerceAtMost(32), 0)?.toString().orEmpty()
            if (after.isEmpty()) return
            val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
            if (extracted != null && extracted.selectionEnd >= 0) {
                val maxEnd = extracted.text?.length ?: (extracted.selectionEnd + after.length)
                val target = (extracted.selectionEnd + stepsRight.coerceAtMost(after.length)).coerceAtMost(maxEnd)
                ic.setSelection(target, target)
            }
        }
    }
}
