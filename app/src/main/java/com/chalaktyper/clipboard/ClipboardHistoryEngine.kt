package com.chalaktyper.clipboard

import kotlinx.serialization.Serializable

@Serializable
data class ClipboardClip(
    val id: String,
    val text: String,
    val copiedAtEpochMs: Long,
    val isPinned: Boolean = false
)

/**
 * Pure-Kotlin clipboard history manager supporting deduped recent items, pinning,
 * single-item deletion, clearing unpinned items, and deterministic capacity bounds.
 */
class ClipboardHistoryEngine(
    initialClips: List<ClipboardClip> = emptyList(),
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val lock = Any()
    private val clips = ArrayList<ClipboardClip>(initialClips)
    private var seqCounter = 0L

    fun restore(items: List<ClipboardClip>) {
        synchronized(lock) {
            clips.clear()
            clips.addAll(items)
        }
    }

    fun addClip(rawText: String, nowMs: Long = clockMs()): Boolean {
        if (rawText.isBlank()) return false
        val normalized = if (rawText.length > MAX_CLIP_CHARS) {
            rawText.take(MAX_CLIP_CHARS)
        } else {
            rawText
        }

        synchronized(lock) {
            val existingIdx = clips.indexOfFirst { it.text == normalized }
            val wasPinned = if (existingIdx >= 0) clips[existingIdx].isPinned else false
            val stableId = if (existingIdx >= 0) {
                clips.removeAt(existingIdx).id
            } else {
                seqCounter++
                "clip_${nowMs}_$seqCounter"
            }

            clips.add(
                0,
                ClipboardClip(
                    id = stableId,
                    text = normalized,
                    copiedAtEpochMs = nowMs,
                    isPinned = wasPinned
                )
            )
            trimOverCapacity()
        }
        return true
    }

    fun togglePin(id: String): Boolean {
        synchronized(lock) {
            val idx = clips.indexOfFirst { it.id == id }
            if (idx < 0) return false
            val current = clips[idx]
            clips[idx] = current.copy(isPinned = !current.isPinned)
            trimOverCapacity()
            return true
        }
    }

    fun deleteClip(id: String): Boolean {
        synchronized(lock) {
            return clips.removeAll { it.id == id }
        }
    }

    fun clearUnpinned(): Boolean {
        synchronized(lock) {
            val removed = clips.removeAll { !it.isPinned }
            return removed
        }
    }

    fun clearAll(): Boolean {
        synchronized(lock) {
            if (clips.isEmpty()) return false
            clips.clear()
            return true
        }
    }

    fun sortedClips(): List<ClipboardClip> = synchronized(lock) {
        val pinned = clips
            .filter { it.isPinned }
            .sortedByDescending { it.copiedAtEpochMs }
        val unpinned = clips
            .filterNot { it.isPinned }
            .sortedByDescending { it.copiedAtEpochMs }
        pinned + unpinned
    }

    private fun trimOverCapacity() {
        val pinned = clips.filter { it.isPinned }.sortedByDescending { it.copiedAtEpochMs }.take(MAX_PINNED_CLIPS)
        val unpinned = clips.filterNot { it.isPinned }.sortedByDescending { it.copiedAtEpochMs }.take(MAX_UNPINNED_CLIPS)
        clips.clear()
        clips.addAll(pinned)
        clips.addAll(unpinned)
    }

    companion object {
        const val MAX_PINNED_CLIPS = 25
        const val MAX_UNPINNED_CLIPS = 25
        const val MAX_CLIP_CHARS = 4000
    }
}
