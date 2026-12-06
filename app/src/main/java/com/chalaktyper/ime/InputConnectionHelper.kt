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

data class TypingPrefixContext(
    val currentPrefix: String,
    val previousWord: String?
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

    fun performSmartBackspace(ic: InputConnection?, deleteWord: Boolean): Boolean {
        if (ic == null) return false
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return true
        }

        if (deleteWord) {
            val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            if (before.isEmpty()) return false
            val deleteCount = computeTrailingWordDeleteLength(before)
            return if (deleteCount > 0) {
                ic.deleteSurroundingText(deleteCount, 0)
            } else {
                false
            }
        }

        val before = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty()
        if (before.isEmpty()) return false
        val graphemeLength = computeLastGraphemeLength(before)
        return if (graphemeLength > 0) {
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

    fun captureTypingPrefixAndPrevWord(ic: InputConnection?): TypingPrefixContext {
        if (ic == null) return TypingPrefixContext("", null)
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) return TypingPrefixContext("", null)
        val before = ic.getTextBeforeCursor(96, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(16, 0)?.toString().orEmpty()
        return extractTypingPrefixAndPrevWord(before, after)
    }

    fun extractTypingPrefixAndPrevWord(
        beforeCursor: String,
        afterCursor: String = ""
    ): TypingPrefixContext {
        if (afterCursor.firstOrNull()?.let { isWordBodyChar(it) } == true) {
            return TypingPrefixContext(currentPrefix = "", previousWord = null)
        }

        var idx = beforeCursor.length
        while (idx > 0 && isWordBodyChar(beforeCursor[idx - 1])) {
            idx--
        }
        val currentPrefix = beforeCursor.substring(idx)

        // If typing mid-word, look left of currentPrefix; if immediately after space, look left of space
        var wsEnd = idx
        while (wsEnd > 0 && (beforeCursor[wsEnd - 1] == ' ' || beforeCursor[wsEnd - 1] == '\t')) {
            wsEnd--
        }

        val previousWord = if (wsEnd < idx || currentPrefix.isEmpty()) {
            extractPreviousWordEndingAt(beforeCursor, wsEnd)
        } else {
            // Current prefix wasn't preceded by horizontal space (e.g. preceded by newline or start)
            null
        }

        return TypingPrefixContext(
            currentPrefix = currentPrefix,
            previousWord = previousWord
        )
    }

    fun extractCompletedWordBeforeSeparator(beforeCursor: String): Pair<String, String?>? {
        if (beforeCursor.isEmpty()) return null
        val end = beforeCursor.length
        var start = end
        while (start > 0 && isWordBodyChar(beforeCursor[start - 1])) {
            start--
        }
        if (start == end) return null
        val completed = beforeCursor.substring(start, end)

        var wsIdx = start
        while (wsIdx > 0 && (beforeCursor[wsIdx - 1] == ' ' || beforeCursor[wsIdx - 1] == '\t')) {
            wsIdx--
        }
        val prevWord = if (wsIdx < start) extractPreviousWordEndingAt(beforeCursor, wsIdx) else null
        return completed to prevWord
    }

    fun replacePrefixWithSuggestion(
        ic: InputConnection?,
        prefixLength: Int,
        replacement: String,
        appendSpace: Boolean = true
    ) {
        if (ic == null || replacement.isEmpty()) return
        val after = ic.getTextAfterCursor(4, 0)?.toString().orEmpty()
        val textToCommit = if (appendSpace && after.firstOrNull() != ' ') {
            "$replacement "
        } else {
            replacement
        }
        ic.beginBatchEdit()
        try {
            if (prefixLength > 0) {
                ic.deleteSurroundingText(prefixLength, 0)
            }
            ic.commitText(textToCommit, 1)
        } finally {
            ic.endBatchEdit()
        }
    }

    private fun extractPreviousWordEndingAt(text: String, endExclusive: Int): String? {
        if (endExclusive <= 0) return null
        var idx = endExclusive
        // Do not suggest bigram across sentence terminators or newlines
        val trailingChar = text[idx - 1]
        if (trailingChar == '\n' || trailingChar == '\r' ||
            trailingChar == '.' || trailingChar == '!' || trailingChar == '?'
        ) {
            return null
        }
        // Step past mild separators like commas/colons attached to the previous word
        while (idx > 0 && (text[idx - 1] == ',' || text[idx - 1] == ';' || text[idx - 1] == ':')) {
            idx--
        }
        val wordEnd = idx
        while (idx > 0 && isWordBodyChar(text[idx - 1])) {
            idx--
        }
        return if (idx < wordEnd) text.substring(idx, wordEnd) else null
    }

    private fun isWordBodyChar(ch: Char): Boolean =
        ch.isLetterOrDigit() || ch == '\''
}
