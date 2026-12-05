package com.chalaktyper.dictionary

import android.content.Context
import com.chalaktyper.data.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream

/**
 * Coordinates on-device word/next-word history persistence, Gboard Personal Dictionary imports,
 * and Android System UserDictionary reads across the IME and Companion Settings UI.
 */
class WordRepository(private val context: Context) {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileLock = Any()

    private val historyFile = File(context.filesDir, "chalak_word_history.json")
    private val gboardFile = File(context.filesDir, "gboard_imported_dictionary.json")

    private val engine = WordSuggestionEngine()

    private var lastSystemSyncMs: Long = 0L
    private var lastGboardEntries: List<DictionaryEntry> = emptyList()
    private var lastGboardImportEpochMs: Long = 0L
    private var lastSystemCount: Int = 0
    private var lastSystemAccessible: Boolean = true
    private var pendingPersistJob: Job? = null

    private val _statsState = MutableStateFlow(DictionaryStats())
    val statsState: StateFlow<DictionaryStats> = _statsState.asStateFlow()

    init {
        scope.launch {
            loadPersistedState()
            refreshSystemDictionary(force = true)
        }
    }

    fun getSuggestions(
        prefix: String,
        previousWord: String?,
        settings: AppSettings,
        maxResults: Int = 4
    ): List<WordSuggestion> {
        if (!settings.wordSuggestionsEnabled) return emptyList()
        return engine.suggest(
            prefix = prefix,
            previousWord = previousWord,
            useSystemDict = settings.syncSystemUserDictionary,
            useGboardImport = true,
            useHistory = settings.learnTypingHistory,
            maxResults = maxResults
        )
    }

    fun recordCommittedWord(word: String, previousWord: String?, enabled: Boolean) {
        if (!enabled) return
        val learned = engine.recordWord(word, previousWord)
        if (!learned) return
        publishStats()
        scheduleHistorySave()
    }

    fun refreshSystemDictionary(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSystemSyncMs < SYSTEM_SYNC_THROTTLE_MS) return
        lastSystemSyncMs = now

        scope.launch {
            val result = SystemDictionaryReader.readUserDictionary(context)
            lastSystemAccessible = result.accessible
            if (result.accessible) {
                engine.updateSystemEntries(result.entries)
                lastSystemCount = result.entries.size
            }
            publishStats()
        }
    }

    suspend fun importGboardDictionary(
        inputStream: InputStream,
        fileNameHint: String? = null
    ): GboardImportResult = withContext(Dispatchers.IO) {
        try {
            val parsed = GboardDictionaryParser.parseFromStream(inputStream, fileNameHint)
            if (parsed.isEmpty()) {
                return@withContext GboardImportResult(
                    importedWords = 0,
                    importedShortcuts = 0,
                    errorMessage = "No words found. Export from Gboard → Dictionary → Personal dictionary → Export (.zip)."
                )
            }

            val snapshot = GboardDictionarySnapshot(
                entries = parsed,
                importedAtEpochMs = System.currentTimeMillis()
            )
            synchronized(fileLock) {
                atomicWriteText(gboardFile, json.encodeToString(snapshot))
            }

            lastGboardEntries = parsed
            lastGboardImportEpochMs = snapshot.importedAtEpochMs
            engine.updateGboardEntries(parsed)
            publishStats()

            val shortcutCount = parsed.count { !it.shortcut.isNullOrBlank() }
            GboardImportResult(
                importedWords = parsed.size,
                importedShortcuts = shortcutCount
            )
        } catch (e: Exception) {
            GboardImportResult(
                importedWords = 0,
                importedShortcuts = 0,
                errorMessage = e.message ?: "Failed to read Gboard dictionary file."
            )
        }
    }

    suspend fun clearLearnedHistory() = withContext(Dispatchers.IO) {
        pendingPersistJob?.cancel()
        engine.clearHistory()
        synchronized(fileLock) {
            if (historyFile.exists()) {
                historyFile.delete()
            }
        }
        publishStats()
    }

    suspend fun clearGboardImport() = withContext(Dispatchers.IO) {
        lastGboardEntries = emptyList()
        lastGboardImportEpochMs = 0L
        engine.updateGboardEntries(emptyList())
        synchronized(fileLock) {
            if (gboardFile.exists()) {
                gboardFile.delete()
            }
        }
        publishStats()
    }

    private fun loadPersistedState() {
        synchronized(fileLock) {
            if (historyFile.exists()) {
                val snapshot = runCatching {
                    json.decodeFromString<WordHistorySnapshot>(historyFile.readText())
                }.getOrNull()
                if (snapshot != null) {
                    engine.restoreSnapshot(snapshot)
                }
            }
            if (gboardFile.exists()) {
                val gboard = runCatching {
                    json.decodeFromString<GboardDictionarySnapshot>(gboardFile.readText())
                }.getOrNull()
                if (gboard != null) {
                    lastGboardEntries = gboard.entries
                    lastGboardImportEpochMs = gboard.importedAtEpochMs
                    engine.updateGboardEntries(gboard.entries)
                }
            }
        }
        publishStats()
    }

    private fun scheduleHistorySave() {
        pendingPersistJob?.cancel()
        pendingPersistJob = scope.launch {
            delay(SAVE_DEBOUNCE_MS)
            val snapshot = engine.exportHistorySnapshot()
            synchronized(fileLock) {
                atomicWriteText(historyFile, json.encodeToString(snapshot))
            }
        }
    }

    private fun publishStats() {
        val (learnedWords, learnedPairs) = engine.statsCounts()
        val shortcuts = lastGboardEntries.count { !it.shortcut.isNullOrBlank() }
        _statsState.value = DictionaryStats(
            gboardImportedCount = lastGboardEntries.size,
            gboardShortcutCount = shortcuts,
            lastGboardImportEpochMs = lastGboardImportEpochMs,
            systemSyncedCount = lastSystemCount,
            systemDictionaryAccessible = lastSystemAccessible,
            learnedWordCount = learnedWords,
            learnedPairCount = learnedPairs
        )
    }

    private fun atomicWriteText(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    companion object {
        private const val SAVE_DEBOUNCE_MS = 1_200L
        private const val SYSTEM_SYNC_THROTTLE_MS = 120_000L
    }
}
