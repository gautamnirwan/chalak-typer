package com.chalaktyper.dictionary

import kotlinx.serialization.Serializable

@Serializable
data class DictionaryEntry(
    val word: String,
    val shortcut: String? = null,
    val frequency: Int = 100,
    val locale: String? = null
)

@Serializable
data class LearnedWordStats(
    val count: Int = 1,
    val lastUsedEpochMs: Long = 0L
)

@Serializable
data class WordHistorySnapshot(
    val unigrams: Map<String, LearnedWordStats> = emptyMap(),
    val bigrams: Map<String, Map<String, Int>> = emptyMap()
)

@Serializable
data class GboardDictionarySnapshot(
    val entries: List<DictionaryEntry> = emptyList(),
    val importedAtEpochMs: Long = 0L
)

enum class SuggestionSource {
    SHORTCUT,
    USER_HISTORY,
    GBOARD_IMPORT,
    SYSTEM_DICTIONARY,
    BASELINE
}

data class WordSuggestion(
    val displayWord: String,
    val insertWord: String,
    val source: SuggestionSource,
    val isShortcutMatch: Boolean = false
)

data class DictionaryStats(
    val gboardImportedCount: Int = 0,
    val gboardShortcutCount: Int = 0,
    val lastGboardImportEpochMs: Long = 0L,
    val systemSyncedCount: Int = 0,
    val systemDictionaryAccessible: Boolean = true,
    val learnedWordCount: Int = 0,
    val learnedPairCount: Int = 0
)

data class GboardImportResult(
    val importedWords: Int,
    val importedShortcuts: Int,
    val errorMessage: String? = null
)
