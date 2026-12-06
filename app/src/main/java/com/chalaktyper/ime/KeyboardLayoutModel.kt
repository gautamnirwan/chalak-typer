package com.chalaktyper.ime

import android.view.inputmethod.EditorInfo
import com.chalaktyper.R

enum class KeyboardMode {
    ALPHA,
    SYMBOLS_1,
    SYMBOLS_2,
    EMOJI,
    CLIPBOARD
}

enum class ShiftState {
    OFF,
    SINGLE,
    CAPS_LOCK
}

enum class KeyType {
    CHARACTER,
    SHIFT,
    BACKSPACE,
    SWITCH_SYMBOLS,
    SWITCH_ALPHA,
    SWITCH_SYMBOLS_MORE,
    EMOJI_TOGGLE,
    SPACE,
    ACTION
}

data class KeySpec(
    val id: String,
    val primaryLabel: String,
    val secondaryHint: String? = null,
    val type: KeyType = KeyType.CHARACTER,
    val weight: Float = 1.0f,
    val alternates: List<String> = emptyList()
)

data class KeyboardRowSpec(
    val keys: List<KeySpec>,
    val horizontalInsetWeight: Float = 0f
)

data class ActionKeyMeta(
    val label: String,
    val iconRes: Int,
    val imeAction: Int,
    val isAccent: Boolean
)

object KeyboardLayoutModel {

    private val numberRow = KeyboardRowSpec(
        keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { digit ->
            KeySpec(
                id = "num_$digit",
                primaryLabel = digit,
                type = KeyType.CHARACTER
            )
        }
    )

    private val alphaAlternates: Map<String, List<String>> = mapOf(
        "q" to listOf("1"),
        "w" to listOf("2"),
        "e" to listOf("3", "é", "è", "ê", "ë", "ē"),
        "r" to listOf("4"),
        "t" to listOf("5"),
        "y" to listOf("6", "ý", "ÿ"),
        "u" to listOf("7", "ú", "ù", "û", "ü", "ū"),
        "i" to listOf("8", "í", "ì", "î", "ï", "ī"),
        "o" to listOf("9", "ó", "ò", "ô", "ö", "õ", "ø"),
        "p" to listOf("0"),
        "a" to listOf("@", "á", "à", "â", "ä", "ã", "å", "æ"),
        "s" to listOf("#", "ß", "ś", "š"),
        "d" to listOf("$"),
        "f" to listOf("_"),
        "g" to listOf("&"),
        "h" to listOf("-"),
        "j" to listOf("+"),
        "k" to listOf("("),
        "l" to listOf(")"),
        "z" to listOf("*"),
        "x" to listOf("\""),
        "c" to listOf("ç", "ć", "č", "'"),
        "v" to listOf(":"),
        "b" to listOf(";"),
        "n" to listOf("ñ", "ń", "!"),
        "m" to listOf("?"),
        "." to listOf(",", "!", "?", ":", ";", "@", "#", "…", "/"),
        "," to listOf("'", "\"", "(", ")", "-")
    )

    private val numberHints: Map<String, String> = mapOf(
        "q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5",
        "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0"
    )

    fun buildRows(
        mode: KeyboardMode,
        shiftState: ShiftState,
        showNumbersRow: Boolean,
        actionMeta: ActionKeyMeta
    ): List<KeyboardRowSpec> {
        return when (mode) {
            KeyboardMode.ALPHA -> buildAlphaRows(shiftState, showNumbersRow, actionMeta)
            KeyboardMode.SYMBOLS_1 -> buildSymbols1Rows(actionMeta)
            KeyboardMode.SYMBOLS_2 -> buildSymbols2Rows(actionMeta)
            KeyboardMode.EMOJI, KeyboardMode.CLIPBOARD -> emptyList()
        }
    }

    private fun buildAlphaRows(
        shiftState: ShiftState,
        showNumbersRow: Boolean,
        actionMeta: ActionKeyMeta
    ): List<KeyboardRowSpec> {
        val isUpper = shiftState != ShiftState.OFF
        fun letterKey(lower: String): KeySpec {
            val display = if (isUpper) lower.uppercase() else lower
            val alts = alphaAlternates[lower].orEmpty().map { alt ->
                if (isUpper && alt.length == 1 && alt[0].isLetter()) alt.uppercase() else alt
            }
            return KeySpec(
                id = "key_$lower",
                primaryLabel = display,
                secondaryHint = if (!showNumbersRow) numberHints[lower] else null,
                type = KeyType.CHARACTER,
                alternates = alts
            )
        }

        val rows = mutableListOf<KeyboardRowSpec>()
        if (showNumbersRow) {
            rows += numberRow
        }
        rows += KeyboardRowSpec(
            keys = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map(::letterKey)
        )
        rows += KeyboardRowSpec(
            keys = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map(::letterKey),
            horizontalInsetWeight = 0.5f
        )
        rows += KeyboardRowSpec(
            keys = buildList {
                add(KeySpec(id = "shift", primaryLabel = "", type = KeyType.SHIFT, weight = 1.45f))
                listOf("z", "x", "c", "v", "b", "n", "m").forEach { add(letterKey(it)) }
                add(KeySpec(id = "backspace", primaryLabel = "", type = KeyType.BACKSPACE, weight = 1.45f))
            }
        )
        rows += KeyboardRowSpec(
            keys = listOf(
                KeySpec(id = "symbols", primaryLabel = "?123", type = KeyType.SWITCH_SYMBOLS, weight = 1.35f),
                KeySpec(id = "comma", primaryLabel = ",", type = KeyType.CHARACTER, weight = 0.95f, alternates = alphaAlternates[","].orEmpty()),
                KeySpec(id = "emoji", primaryLabel = "", type = KeyType.EMOJI_TOGGLE, weight = 1.0f),
                KeySpec(id = "space", primaryLabel = "Chalak Typer", type = KeyType.SPACE, weight = 4.1f),
                KeySpec(id = "period", primaryLabel = ".", type = KeyType.CHARACTER, weight = 0.95f, alternates = alphaAlternates["."].orEmpty()),
                KeySpec(id = "action", primaryLabel = actionMeta.label, type = KeyType.ACTION, weight = 1.6f)
            )
        )
        return rows
    }

    private fun buildSymbols1Rows(actionMeta: ActionKeyMeta): List<KeyboardRowSpec> {
        fun charKey(ch: String, alts: List<String> = emptyList(), weight: Float = 1f) =
            KeySpec(id = "sym1_$ch", primaryLabel = ch, type = KeyType.CHARACTER, weight = weight, alternates = alts)

        return listOf(
            numberRow,
            KeyboardRowSpec(
                keys = listOf(
                    charKey("@"), charKey("#"), charKey("$", listOf("₹", "€", "£", "¥")),
                    charKey("_"), charKey("&"), charKey("-"), charKey("+"),
                    charKey("("), charKey(")"), charKey("/")
                )
            ),
            KeyboardRowSpec(
                keys = listOf(
                    KeySpec(id = "sym_more", primaryLabel = "=\\<", type = KeyType.SWITCH_SYMBOLS_MORE, weight = 1.45f),
                    charKey("*"), charKey("\""), charKey("'"), charKey(":"),
                    charKey(";"), charKey("!"), charKey("?"),
                    KeySpec(id = "backspace", primaryLabel = "", type = KeyType.BACKSPACE, weight = 1.45f)
                )
            ),
            KeyboardRowSpec(
                keys = listOf(
                    KeySpec(id = "abc", primaryLabel = "ABC", type = KeyType.SWITCH_ALPHA, weight = 1.45f),
                    charKey(",", weight = 1.0f),
                    KeySpec(id = "emoji", primaryLabel = "", type = KeyType.EMOJI_TOGGLE, weight = 1.0f),
                    KeySpec(id = "space", primaryLabel = "Space", type = KeyType.SPACE, weight = 4.0f),
                    charKey(".", listOf("…", "/", "\\"), weight = 1.0f),
                    KeySpec(id = "action", primaryLabel = actionMeta.label, type = KeyType.ACTION, weight = 1.55f)
                )
            )
        )
    }

    private fun buildSymbols2Rows(actionMeta: ActionKeyMeta): List<KeyboardRowSpec> {
        fun charKey(ch: String, weight: Float = 1f) =
            KeySpec(id = "sym2_$ch", primaryLabel = ch, type = KeyType.CHARACTER, weight = weight)

        return listOf(
            KeyboardRowSpec(
                keys = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆").map { charKey(it) }
            ),
            KeyboardRowSpec(
                keys = listOf("₹", "£", "€", "¥", "^", "°", "=", "{", "}", "\\").map { charKey(it) }
            ),
            KeyboardRowSpec(
                keys = listOf(
                    KeySpec(id = "sym_back", primaryLabel = "?123", type = KeyType.SWITCH_SYMBOLS, weight = 1.45f),
                    charKey("%"), charKey("©"), charKey("®"), charKey("™"),
                    charKey("✓"), charKey("["), charKey("]"),
                    KeySpec(id = "backspace", primaryLabel = "", type = KeyType.BACKSPACE, weight = 1.45f)
                )
            ),
            KeyboardRowSpec(
                keys = listOf(
                    KeySpec(id = "abc", primaryLabel = "ABC", type = KeyType.SWITCH_ALPHA, weight = 1.45f),
                    charKey("<", weight = 1.0f),
                    KeySpec(id = "emoji", primaryLabel = "", type = KeyType.EMOJI_TOGGLE, weight = 1.0f),
                    KeySpec(id = "space", primaryLabel = "Space", type = KeyType.SPACE, weight = 4.0f),
                    charKey(">", weight = 1.0f),
                    KeySpec(id = "action", primaryLabel = actionMeta.label, type = KeyType.ACTION, weight = 1.55f)
                )
            )
        )
    }

    fun resolveActionMeta(editorInfo: EditorInfo?): ActionKeyMeta {
        val imeAction = if (editorInfo != null) {
            editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION
        } else {
            EditorInfo.IME_ACTION_NONE
        }
        val noEnterAction = editorInfo != null &&
            (editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0

        if (noEnterAction) {
            return ActionKeyMeta(
                label = "↵",
                iconRes = R.drawable.ic_enter,
                imeAction = EditorInfo.IME_ACTION_NONE,
                isAccent = false
            )
        }

        return when (imeAction) {
            EditorInfo.IME_ACTION_SEND -> ActionKeyMeta("Send", R.drawable.ic_send, imeAction, true)
            EditorInfo.IME_ACTION_SEARCH -> ActionKeyMeta("Search", R.drawable.ic_search, imeAction, true)
            EditorInfo.IME_ACTION_GO -> ActionKeyMeta("Go", R.drawable.ic_enter, imeAction, true)
            EditorInfo.IME_ACTION_NEXT -> ActionKeyMeta("Next", R.drawable.ic_enter, imeAction, true)
            EditorInfo.IME_ACTION_DONE -> ActionKeyMeta("Done", R.drawable.ic_check, imeAction, true)
            else -> ActionKeyMeta("↵", R.drawable.ic_enter, EditorInfo.IME_ACTION_NONE, false)
        }
    }
}
