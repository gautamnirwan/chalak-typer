package com.chalaktyper.ime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChatMessageLine(
    val sender: SenderRole,
    val text: String
) {
    enum class SenderRole {
        THEM,
        YOU,
        UNKNOWN
    }
}

data class ChatScreenContext(
    val packageName: String,
    val appDisplayName: String,
    val contactName: String? = null,
    val messages: List<ChatMessageLine> = emptyList(),
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    val latestIncomingMessage: String?
        get() = messages.lastOrNull { it.sender == ChatMessageLine.SenderRole.THEM }?.text
            ?: messages.lastOrNull()?.text

    fun isFresh(nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = MAX_CONTEXT_AGE_MS): Boolean {
        return messages.isNotEmpty() && (nowMs - capturedAtMs) <= maxAgeMs
    }

    fun formatForGeminiPrompt(): String = buildString {
        append("App: ").append(appDisplayName)
        if (!contactName.isNullOrBlank()) {
            append(" | Chat: ").append(contactName)
        }
        append("\nRecent conversation (oldest to newest):\n")
        messages.forEach { msg ->
            val tag = when (msg.sender) {
                ChatMessageLine.SenderRole.THEM -> "[Them]"
                ChatMessageLine.SenderRole.YOU -> "[You]"
                ChatMessageLine.SenderRole.UNKNOWN -> "[Message]"
            }
            append(tag).append(": ").append(msg.text).append('\n')
        }
        latestIncomingMessage?.let { latest ->
            append("\nGenerate 3 concise replies responding directly to the latest incoming message: \"").append(latest).append('"')
        }
    }

    companion object {
        const val MAX_CONTEXT_AGE_MS = 5 * 60 * 1000L
    }
}

/**
 * Ephemeral in-memory store holding only the latest visible chat context.
 * Never persisted to disk or logged.
 */
object ScreenContextStore {

    private val _latestContext = MutableStateFlow<ChatScreenContext?>(null)
    val latestContext: StateFlow<ChatScreenContext?> = _latestContext.asStateFlow()

    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _serviceConnected.value = connected
        if (!connected) {
            clear()
        }
    }

    fun updateContext(context: ChatScreenContext) {
        if (context.messages.isNotEmpty()) {
            _latestContext.value = context
        }
    }

    fun getFreshContextOrNull(nowMs: Long = System.currentTimeMillis()): ChatScreenContext? {
        val current = _latestContext.value ?: return null
        return if (current.isFresh(nowMs)) current else null
    }

    fun clear() {
        _latestContext.value = null
    }
}
