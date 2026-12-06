package com.chalaktyper.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Coordinates on-device clipboard history persistence and safe syncing with Android's system clipboard.
 */
class ClipboardHistoryManager(private val context: Context) {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileLock = Any()
    private val historyFile = File(context.filesDir, "chalak_clipboard_history.json")
    private val engine = ClipboardHistoryEngine()

    private val _clipsState = MutableStateFlow<List<ClipboardClip>>(emptyList())
    val clipsState: StateFlow<List<ClipboardClip>> = _clipsState.asStateFlow()

    init {
        scope.launch {
            loadPersistedClips()
        }
    }

    fun syncFromSystemClipboard(clipboardManager: ClipboardManager?, enabled: Boolean) {
        if (!enabled || clipboardManager == null) return
        val clip = runCatching { clipboardManager.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return

        // Respect Android 13+ sensitive content flag (passwords / OTP managers)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isSensitive = clip.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            if (isSensitive) return
        }

        val text = runCatching {
            clip.getItemAt(0).coerceToText(context)?.toString()
        }.getOrNull() ?: return

        if (engine.addClip(text)) {
            publishAndPersist()
        }
    }

    fun recordClip(text: String, enabled: Boolean) {
        if (!enabled) return
        if (engine.addClip(text)) {
            publishAndPersist()
        }
    }

    fun togglePin(id: String) {
        if (engine.togglePin(id)) {
            publishAndPersist()
        }
    }

    fun deleteClip(id: String) {
        if (engine.deleteClip(id)) {
            publishAndPersist()
        }
    }

    fun clearUnpinned() {
        if (engine.clearUnpinned()) {
            publishAndPersist()
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        engine.clearAll()
        synchronized(fileLock) {
            if (historyFile.exists()) {
                historyFile.delete()
            }
        }
        _clipsState.value = emptyList()
    }

    private fun loadPersistedClips() {
        synchronized(fileLock) {
            if (!historyFile.exists()) return
            val loaded = runCatching {
                json.decodeFromString<List<ClipboardClip>>(historyFile.readText())
            }.getOrNull()
            if (loaded != null) {
                engine.restore(loaded)
                _clipsState.value = engine.sortedClips()
            }
        }
    }

    private fun publishAndPersist() {
        val sorted = engine.sortedClips()
        _clipsState.value = sorted
        scope.launch {
            synchronized(fileLock) {
                val tmp = File(historyFile.parentFile, "${historyFile.name}.tmp")
                tmp.writeText(json.encodeToString(sorted))
                if (!tmp.renameTo(historyFile)) {
                    historyFile.writeText(json.encodeToString(sorted))
                    tmp.delete()
                }
            }
        }
    }
}
