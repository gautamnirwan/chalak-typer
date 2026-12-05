package com.chalaktyper.dictionary

import android.content.Context
import android.provider.UserDictionary

data class SystemDictionaryReadResult(
    val entries: List<DictionaryEntry>,
    val accessible: Boolean
)

/**
 * Reads words saved in Android's System Personal Dictionary ([UserDictionary.Words.CONTENT_URI]).
 *
 * Starting on Android 6.0 (API 23+), regular app processes receive a SecurityException when
 * querying [UserDictionary.Words.CONTENT_URI], while the active InputMethodService is explicitly
 * permitted to query and write to it.
 */
object SystemDictionaryReader {

    fun readUserDictionary(context: Context): SystemDictionaryReadResult {
        val projection = arrayOf(
            UserDictionary.Words.WORD,
            UserDictionary.Words.SHORTCUT,
            UserDictionary.Words.FREQUENCY,
            UserDictionary.Words.LOCALE
        )

        return try {
            val entries = ArrayList<DictionaryEntry>()
            val seen = HashSet<String>()
            context.contentResolver.query(
                UserDictionary.Words.CONTENT_URI,
                projection,
                null,
                null,
                "${UserDictionary.Words.FREQUENCY} DESC"
            )?.use { cursor ->
                val wordIdx = cursor.getColumnIndex(UserDictionary.Words.WORD)
                val shortcutIdx = cursor.getColumnIndex(UserDictionary.Words.SHORTCUT)
                val freqIdx = cursor.getColumnIndex(UserDictionary.Words.FREQUENCY)
                val localeIdx = cursor.getColumnIndex(UserDictionary.Words.LOCALE)

                while (cursor.moveToNext() && entries.size < MAX_SYSTEM_ENTRIES) {
                    val rawWord = if (wordIdx >= 0) cursor.getString(wordIdx) else null
                    val word = rawWord?.trim().orEmpty()
                    if (word.isEmpty()) continue

                    val shortcut = if (shortcutIdx >= 0) {
                        cursor.getString(shortcutIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    val frequency = if (freqIdx >= 0) cursor.getInt(freqIdx).coerceAtLeast(1) else 100
                    val locale = if (localeIdx >= 0) {
                        cursor.getString(localeIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }

                    val dedupKey = "${word.lowercase()}\u0000${shortcut.orEmpty().lowercase()}"
                    if (seen.add(dedupKey)) {
                        entries.add(
                            DictionaryEntry(
                                word = word,
                                shortcut = shortcut,
                                frequency = frequency,
                                locale = locale
                            )
                        )
                    }
                }
            }
            SystemDictionaryReadResult(entries = entries, accessible = true)
        } catch (_: SecurityException) {
            // Expected on API 23+ if queried outside active InputMethodService context
            SystemDictionaryReadResult(entries = emptyList(), accessible = false)
        } catch (_: Exception) {
            SystemDictionaryReadResult(entries = emptyList(), accessible = false)
        }
    }

    private const val MAX_SYSTEM_ENTRIES = 10_000
}
