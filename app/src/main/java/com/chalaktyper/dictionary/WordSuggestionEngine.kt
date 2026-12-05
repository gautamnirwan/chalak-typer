package com.chalaktyper.dictionary

import kotlin.math.abs

/**
 * Pure-Kotlin suggestion & local word-history engine combining:
 * 1. Exact shortcut expansions from Gboard Personal Dictionary imports & Android UserDictionary
 * 2. On-device unigram frequency + recency & next-word bigram history
 * 3. Gboard Personal Dictionary imported words
 * 4. Android System UserDictionary words
 * 5. Lightweight conversational English/Hinglish baseline vocabulary
 */
class WordSuggestionEngine(
    initialHistory: WordHistorySnapshot = WordHistorySnapshot(),
    initialGboardEntries: List<DictionaryEntry> = emptyList(),
    initialSystemEntries: List<DictionaryEntry> = emptyList(),
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()

    private val unigrams = HashMap<String, LearnedWordStats>(initialHistory.unigrams.size + 64)
    private val bigrams = HashMap<String, HashMap<String, Int>>(initialHistory.bigrams.size + 32)
    private var gboardEntries: List<DictionaryEntry> = initialGboardEntries
    private var systemEntries: List<DictionaryEntry> = initialSystemEntries

    init {
        synchronized(lock) {
            unigrams.putAll(initialHistory.unigrams)
            initialHistory.bigrams.forEach { (prev, nexts) ->
                bigrams[prev] = HashMap(nexts)
            }
        }
    }

    fun updateSystemEntries(entries: List<DictionaryEntry>) {
        synchronized(lock) {
            systemEntries = entries
        }
    }

    fun updateGboardEntries(entries: List<DictionaryEntry>) {
        synchronized(lock) {
            gboardEntries = entries
        }
    }

    fun clearHistory() {
        synchronized(lock) {
            unigrams.clear()
            bigrams.clear()
        }
    }

    fun restoreSnapshot(snapshot: WordHistorySnapshot) {
        synchronized(lock) {
            unigrams.clear()
            unigrams.putAll(snapshot.unigrams)
            bigrams.clear()
            snapshot.bigrams.forEach { (prev, nexts) ->
                bigrams[prev] = HashMap(nexts)
            }
        }
    }

    fun exportHistorySnapshot(): WordHistorySnapshot = synchronized(lock) {
        WordHistorySnapshot(
            unigrams = HashMap(unigrams),
            bigrams = bigrams.mapValues { (_, nextMap) -> HashMap(nextMap) }
        )
    }

    fun statsCounts(): Pair<Int, Int> = synchronized(lock) {
        val pairCount = bigrams.values.sumOf { it.size }
        unigrams.size to pairCount
    }

    fun recordWord(rawWord: String, previousRawWord: String? = null): Boolean {
        val word = normalizeForStorage(rawWord) ?: return false
        val prev = previousRawWord?.let { normalizeForStorage(it) }

        synchronized(lock) {
            val now = clockMs()
            val prevStats = unigrams[word]
            unigrams[word] = LearnedWordStats(
                count = (prevStats?.count ?: 0) + 1,
                lastUsedEpochMs = now
            )

            if (prev != null && !prev.equals(word, ignoreCase = true)) {
                val map = bigrams.getOrPut(prev.lowercase()) { HashMap() }
                map[word] = (map[word] ?: 0) + 1
                if (map.size > MAX_NEXT_PER_WORD) {
                    val weakest = map.minByOrNull { it.value }?.key
                    if (weakest != null) map.remove(weakest)
                }
                if (bigrams.size > MAX_BIGRAM_KEYS) {
                    val weakestPrev = bigrams.minByOrNull { (_, m) -> m.values.sum() }?.key
                    if (weakestPrev != null) bigrams.remove(weakestPrev)
                }
            }

            if (unigrams.size > MAX_UNIGRAMS) {
                trimLowestScoringUnigrams()
            }
        }
        return true
    }

    fun suggest(
        prefix: String,
        previousWord: String?,
        useSystemDict: Boolean,
        useGboardImport: Boolean,
        useHistory: Boolean,
        maxResults: Int = 4
    ): List<WordSuggestion> {
        val cleanPrefix = prefix.trim()
        val prevKey = previousWord?.trim()?.trimPunctuation()?.lowercase()?.takeIf { it.isNotEmpty() }

        val historySnapshot: WordHistorySnapshot
        val gboardSnapshot: List<DictionaryEntry>
        val systemSnapshot: List<DictionaryEntry>

        synchronized(lock) {
            historySnapshot = if (useHistory) {
                WordHistorySnapshot(
                    unigrams = HashMap(unigrams),
                    bigrams = prevKey?.let { key ->
                        bigrams[key]?.let { mapOf(key to HashMap(it)) }
                    } ?: emptyMap()
                )
            } else {
                WordHistorySnapshot()
            }
            gboardSnapshot = if (useGboardImport) gboardEntries else emptyList()
            systemSnapshot = if (useSystemDict) systemEntries else emptyList()
        }

        val now = clockMs()
        if (cleanPrefix.isEmpty()) {
            return suggestNextWords(
                prevKey = prevKey,
                history = historySnapshot,
                gboard = gboardSnapshot,
                system = systemSnapshot,
                nowMs = now,
                maxResults = maxResults
            )
        }

        return suggestByPrefix(
            prefix = cleanPrefix,
            prevKey = prevKey,
            history = historySnapshot,
            gboard = gboardSnapshot,
            system = systemSnapshot,
            nowMs = now,
            maxResults = maxResults
        )
    }

    private fun suggestByPrefix(
        prefix: String,
        prevKey: String?,
        history: WordHistorySnapshot,
        gboard: List<DictionaryEntry>,
        system: List<DictionaryEntry>,
        nowMs: Long,
        maxResults: Int
    ): List<WordSuggestion> {
        val prefixLower = prefix.lowercase()
        val nextBoostMap = prevKey?.let { history.bigrams[it] }.orEmpty()
        val starterBoostSet = prevKey?.let { BaselineVocabulary.starterBigrams[it] }.orEmpty()
            .map { it.lowercase() }
            .toSet()

        data class ScoredCandidate(
            val suggestion: WordSuggestion,
            val score: Double
        )

        val bestByInsert = HashMap<String, ScoredCandidate>()

        fun consider(
            rawCandidate: String,
            source: SuggestionSource,
            baseScore: Double,
            isShortcut: Boolean = false,
            preserveOriginalCase: Boolean = false
        ) {
            val formatted = if (preserveOriginalCase || rawCandidate.any { it.isWhitespace() }) {
                rawCandidate
            } else {
                applyPrefixCasing(prefix, rawCandidate)
            }
            val key = formatted.lowercase()
            val candidateLower = rawCandidate.lowercase()
            val bigramBoost = (nextBoostMap[rawCandidate] ?: nextBoostMap[candidateLower] ?: 0) * 180.0 +
                if (candidateLower in starterBoostSet) 60.0 else 0.0
            val exactBonus = if (candidateLower == prefixLower && !isShortcut) 15.0 else 0.0
            val total = baseScore + bigramBoost + exactBonus

            val existing = bestByInsert[key]
            if (existing == null || total > existing.score) {
                bestByInsert[key] = ScoredCandidate(
                    suggestion = WordSuggestion(
                        displayWord = formatted,
                        insertWord = formatted,
                        source = source,
                        isShortcutMatch = isShortcut
                    ),
                    score = total
                )
            }
        }

        // 1. Exact / prefix shortcut matches from Gboard & System Dictionary
        for (entry in gboard) {
            val sc = entry.shortcut ?: continue
            val scLower = sc.lowercase()
            if (scLower == prefixLower) {
                consider(entry.word, SuggestionSource.SHORTCUT, 10_000.0 + entry.frequency, isShortcut = true, preserveOriginalCase = true)
            } else if (prefixLower.length >= 2 && scLower.startsWith(prefixLower)) {
                consider(entry.word, SuggestionSource.SHORTCUT, 3_500.0 + entry.frequency, isShortcut = true, preserveOriginalCase = true)
            }
        }
        for (entry in system) {
            val sc = entry.shortcut ?: continue
            val scLower = sc.lowercase()
            if (scLower == prefixLower) {
                consider(entry.word, SuggestionSource.SHORTCUT, 9_500.0 + entry.frequency, isShortcut = true, preserveOriginalCase = true)
            } else if (prefixLower.length >= 2 && scLower.startsWith(prefixLower)) {
                consider(entry.word, SuggestionSource.SHORTCUT, 3_200.0 + entry.frequency, isShortcut = true, preserveOriginalCase = true)
            }
        }

        // 2. Prefix matches across learned history, Gboard import, system dictionary, and baseline
        for ((word, stats) in history.unigrams) {
            val lower = word.lowercase()
            if (lower.startsWith(prefixLower)) {
                val recencyBonus = computeRecencyBonus(stats.lastUsedEpochMs, nowMs)
                val lengthPenalty = (lower.length - prefixLower.length) * 2.5
                val score = 1_200.0 + stats.count.coerceAtMost(200) * 40.0 + recencyBonus - lengthPenalty
                consider(word, SuggestionSource.USER_HISTORY, score, preserveOriginalCase = hasInternalUpperCase(word))
            }
        }

        for (entry in gboard) {
            val lower = entry.word.lowercase()
            if (lower.startsWith(prefixLower)) {
                val lengthPenalty = (lower.length - prefixLower.length) * 2.0
                val preserveCase = entry.word.firstOrNull()?.isUpperCase() == true
                consider(
                    entry.word,
                    SuggestionSource.GBOARD_IMPORT,
                    900.0 + entry.frequency * 2.0 - lengthPenalty,
                    preserveOriginalCase = preserveCase
                )
            }
        }

        for (entry in system) {
            val lower = entry.word.lowercase()
            if (lower.startsWith(prefixLower)) {
                val lengthPenalty = (lower.length - prefixLower.length) * 2.0
                val preserveCase = entry.word.firstOrNull()?.isUpperCase() == true
                consider(
                    entry.word,
                    SuggestionSource.SYSTEM_DICTIONARY,
                    850.0 + entry.frequency * 2.0 - lengthPenalty,
                    preserveOriginalCase = preserveCase
                )
            }
        }

        BaselineVocabulary.words.forEachIndexed { idx, word ->
            if (word.startsWith(prefixLower)) {
                val rankBonus = (BaselineVocabulary.words.size - idx) * 1.2
                val lengthPenalty = (word.length - prefixLower.length) * 2.0
                consider(word, SuggestionSource.BASELINE, 300.0 + rankBonus - lengthPenalty)
            }
        }

        // 3. Light 1-edit typo tolerance when prefix hits are sparse
        if (bestByInsert.size < maxResults && prefixLower.length >= 3) {
            for ((word, stats) in history.unigrams) {
                val lower = word.lowercase()
                if (!lower.startsWith(prefixLower) && isWithinOneEdit(prefixLower, lower)) {
                    consider(word, SuggestionSource.USER_HISTORY, 450.0 + stats.count * 25.0)
                }
            }
            for (entry in gboard) {
                val lower = entry.word.lowercase()
                if (!lower.startsWith(prefixLower) && isWithinOneEdit(prefixLower, lower)) {
                    consider(entry.word, SuggestionSource.GBOARD_IMPORT, 380.0 + entry.frequency)
                }
            }
            BaselineVocabulary.words.forEachIndexed { idx, word ->
                if (!word.startsWith(prefixLower) && isWithinOneEdit(prefixLower, word)) {
                    consider(word, SuggestionSource.BASELINE, 180.0 + (BaselineVocabulary.words.size - idx) * 0.4)
                }
            }
        }

        return bestByInsert.values
            .sortedByDescending { it.score }
            .take(maxResults)
            .map { it.suggestion }
    }

    private fun suggestNextWords(
        prevKey: String?,
        history: WordHistorySnapshot,
        gboard: List<DictionaryEntry>,
        system: List<DictionaryEntry>,
        nowMs: Long,
        maxResults: Int
    ): List<WordSuggestion> {
        val candidates = HashMap<String, Pair<WordSuggestion, Double>>()

        fun addCandidate(word: String, source: SuggestionSource, score: Double) {
            val key = word.lowercase()
            val existing = candidates[key]
            if (existing == null || score > existing.second) {
                candidates[key] = WordSuggestion(
                    displayWord = word,
                    insertWord = word,
                    source = source
                ) to score
            }
        }

        if (prevKey != null) {
            history.bigrams[prevKey]?.forEach { (nextWord, count) ->
                addCandidate(nextWord, SuggestionSource.USER_HISTORY, 2_000.0 + count * 150.0)
            }
            BaselineVocabulary.starterBigrams[prevKey]?.forEachIndexed { idx, nextWord ->
                addCandidate(nextWord, SuggestionSource.BASELINE, 750.0 - idx * 20.0)
            }
        }

        // Fill remaining slots with top frequent user history & dictionary words
        if (candidates.size < maxResults) {
            history.unigrams.entries
                .asSequence()
                .filter { (w, _) -> prevKey == null || !w.equals(prevKey, ignoreCase = true) }
                .sortedByDescending { (_, s) -> s.count * 40.0 + computeRecencyBonus(s.lastUsedEpochMs, nowMs) }
                .take(maxResults * 2)
                .forEach { (word, stats) ->
                    addCandidate(word, SuggestionSource.USER_HISTORY, 400.0 + stats.count * 20.0)
                }
        }

        if (candidates.size < maxResults) {
            gboard.asSequence()
                .filter { it.shortcut == null && (prevKey == null || !it.word.equals(prevKey, ignoreCase = true)) }
                .take(maxResults)
                .forEachIndexed { idx, entry ->
                    addCandidate(entry.word, SuggestionSource.GBOARD_IMPORT, 250.0 + entry.frequency - idx)
                }
        }

        if (candidates.size < maxResults) {
            system.asSequence()
                .filter { prevKey == null || !it.word.equals(prevKey, ignoreCase = true) }
                .take(maxResults)
                .forEachIndexed { idx, entry ->
                    addCandidate(entry.word, SuggestionSource.SYSTEM_DICTIONARY, 220.0 + entry.frequency - idx)
                }
        }

        if (candidates.size < maxResults && prevKey != null) {
            listOf("I", "you", "the", "yes", "okay").forEachIndexed { idx, w ->
                addCandidate(w, SuggestionSource.BASELINE, 50.0 - idx)
            }
        }

        return candidates.values
            .sortedByDescending { it.second }
            .take(maxResults)
            .map { it.first }
    }

    private fun trimLowestScoringUnigrams() {
        val sortedKeys = unigrams.entries
            .sortedBy { (_, stats) -> stats.count.toDouble() }
            .map { it.key }
        val toRemove = unigrams.size - MAX_UNIGRAMS
        for (i in 0 until toRemove) {
            unigrams.remove(sortedKeys[i])
        }
    }

    private fun computeRecencyBonus(lastUsedEpochMs: Long, nowMs: Long): Double {
        if (lastUsedEpochMs <= 0L || nowMs <= lastUsedEpochMs) return 0.0
        val hoursAgo = (nowMs - lastUsedEpochMs).toDouble() / 3_600_000.0
        return when {
            hoursAgo < 1.0 -> 260.0
            hoursAgo < 24.0 -> 140.0
            hoursAgo < 168.0 -> 60.0
            else -> 10.0
        }
    }

    private fun applyPrefixCasing(prefix: String, word: String): String {
        if (prefix.isEmpty() || word.isEmpty()) return word
        if (hasInternalUpperCase(word)) return word
        val letters = prefix.filter { it.isLetter() }
        if (letters.length > 1 && letters.all { it.isUpperCase() }) {
            return word.uppercase()
        }
        if (prefix.first().isUpperCase()) {
            return word.replaceFirstChar { it.uppercaseChar() }
        }
        return word
    }

    private fun hasInternalUpperCase(word: String): Boolean =
        word.drop(1).any { it.isUpperCase() }

    companion object {
        private const val MAX_UNIGRAMS = 2_500
        private const val MAX_BIGRAM_KEYS = 800
        private const val MAX_NEXT_PER_WORD = 8

        fun isLearnableWord(token: String): Boolean {
            if (token.length !in 2..32) return false
            if (!token.any { it.isLetter() }) return false
            if (token.count { it.isDigit() } > 2) return false
            if (token.contains("://") || token.contains("@")) return false
            if (token.startsWith("AQ.") || token.startsWith("AIza")) return false
            return true
        }

        internal fun normalizeForStorage(raw: String): String? {
            val cleaned = raw.trim().trimPunctuation()
            if (!isLearnableWord(cleaned)) return null
            // Preserve intentional CamelCase/acronyms; fold sentence-start Case ("Hello" -> "hello")
            return if (cleaned.drop(1).any { it.isUpperCase() }) cleaned else cleaned.lowercase()
        }

        internal fun isWithinOneEdit(a: String, b: String): Boolean {
            if (abs(a.length - b.length) > 1) return false
            if (a == b) return true
            var i = 0
            var j = 0
            var edits = 0
            while (i < a.length && j < b.length) {
                if (a[i] == b[j]) {
                    i++
                    j++
                } else {
                    edits++
                    if (edits > 1) return false
                    // Check adjacent character swap (transposition: "teh" vs "the")
                    if (a.length == b.length &&
                        i + 1 < a.length &&
                        a[i] == b[j + 1] &&
                        a[i + 1] == b[j]
                    ) {
                        i += 2
                        j += 2
                    } else if (a.length > b.length) {
                        i++
                    } else if (b.length > a.length) {
                        j++
                    } else {
                        i++
                        j++
                    }
                }
            }
            if (i < a.length || j < b.length) edits++
            return edits <= 1
        }
    }
}

private fun String.trimPunctuation(): String =
    trim { ch ->
        !ch.isLetterOrDigit() && ch != '\'' && ch != '-'
    }
