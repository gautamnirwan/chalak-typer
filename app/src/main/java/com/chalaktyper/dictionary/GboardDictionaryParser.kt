package com.chalaktyper.dictionary

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

/**
 * Parses Gboard Personal Dictionary exports (.zip containing dictionary.txt, or plain dictionary.txt).
 *
 * Expected Gboard TSV format:
 *   # Gboard Dictionary version:1
 *   # Gboard Dictionary format:shortcut word language_tag pos_tag
 *   omw	On my way!	en
 *   	customword	*
 */
object GboardDictionaryParser {

    private const val MAX_DECOMPRESSED_BYTES = 4 * 1024 * 1024 // 4 MB safety cap
    private const val MAX_ENTRIES = 50_000
    private const val MAX_WORD_LENGTH = 80
    private const val MAX_SHORTCUT_LENGTH = 32

    fun parseFromStream(
        inputStream: InputStream,
        fileNameHint: String? = null
    ): List<DictionaryEntry> {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(4)
        val header = ByteArray(4)
        val readCount = buffered.read(header)
        buffered.reset()

        val looksLikeZip = (readCount >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) ||
            fileNameHint?.endsWith(".zip", ignoreCase = true) == true

        val rawTexts = if (looksLikeZip) {
            extractTextsFromZip(buffered)
        } else {
            listOf(readStreamBounded(buffered, MAX_DECOMPRESSED_BYTES))
        }

        if (rawTexts.isEmpty()) return emptyList()

        val deduped = LinkedHashMap<String, DictionaryEntry>()
        for (text in rawTexts) {
            for (entry in parseTsvText(text)) {
                val key = "${entry.word.lowercase()}\u0000${entry.shortcut.orEmpty().lowercase()}"
                if (!deduped.containsKey(key)) {
                    deduped[key] = entry
                    if (deduped.size >= MAX_ENTRIES) {
                        return deduped.values.toList()
                    }
                }
            }
        }
        return deduped.values.toList()
    }

    internal fun parseTsvText(rawText: String): List<DictionaryEntry> {
        val results = ArrayList<DictionaryEntry>()
        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r').removePrefix("\uFEFF")
            if (line.isBlank() || line.startsWith("#")) return@forEach

            val cols = line.split('\t')
            val (shortcutRaw, wordRaw, localeRaw) = when {
                cols.size >= 3 -> Triple(cols[0], cols[1], cols[2])
                cols.size == 2 -> Triple(cols[0], cols[1], "")
                else -> {
                    // Fallback if file is plain one-word-per-line list
                    Triple("", cols[0], "")
                }
            }

            val word = wordRaw.trim()
            if (word.isEmpty() || word.length > MAX_WORD_LENGTH) return@forEach

            val shortcut = shortcutRaw.trim()
                .takeIf { it.isNotEmpty() && it.length <= MAX_SHORTCUT_LENGTH && !it.equals(word, ignoreCase = false) }
            val locale = localeRaw.trim().takeIf { it.isNotEmpty() && it != "*" }

            results.add(
                DictionaryEntry(
                    word = word,
                    shortcut = shortcut,
                    frequency = if (shortcut != null) 220 else 180,
                    locale = locale
                )
            )
            if (results.size >= MAX_ENTRIES) return results
        }
        return results
    }

    private fun extractTextsFromZip(stream: InputStream): List<String> {
        val texts = mutableListOf<String>()
        var remainingBudget = MAX_DECOMPRESSED_BYTES
        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && remainingBudget > 0) {
                val lowerName = entry.name.lowercase()
                val isCandidateText = !entry.isDirectory && (
                    lowerName.endsWith("dictionary.txt") ||
                        lowerName.endsWith(".txt") ||
                        lowerName.endsWith(".tsv")
                    )
                if (isCandidateText) {
                    val content = readStreamBounded(zis, remainingBudget)
                    remainingBudget -= content.toByteArray(StandardCharsets.UTF_8).size
                    if (content.isNotBlank()) {
                        texts.add(content)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return texts
    }

    private fun readStreamBounded(stream: InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val n = stream.read(buffer, 0, toRead)
            if (n <= 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }
}
