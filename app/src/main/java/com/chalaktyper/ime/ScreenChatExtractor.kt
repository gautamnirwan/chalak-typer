package com.chalaktyper.ime

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

data class ExtractedUiNode(
    val text: String,
    val viewId: String?,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val isEditable: Boolean,
    val isPassword: Boolean
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

object SupportedChatApps {

    private val packageToName: Map<String, String> = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.instagram.android" to "Instagram",
        "org.telegram.messenger" to "Telegram",
        "org.telegram.messenger.web" to "Telegram",
        "org.telegram.plus" to "Telegram Plus",
        "com.google.android.apps.messaging" to "Messages",
        "com.samsung.android.messaging" to "Messages",
        "com.facebook.orca" to "Messenger",
        "com.discord" to "Discord",
        "com.Slack" to "Slack",
        "org.thoughtcrime.securesms" to "Signal",
        "com.snapchat.android" to "Snapchat",
        "com.linkedin.android" to "LinkedIn",
        "com.viber.voip" to "Viber",
        "jp.naver.line.android" to "LINE",
        "com.chalaktyper" to "Chalak Typer Playground",
        "com.chalaktyper.debug" to "Chalak Typer Playground"
    )

    val displayNamesSummary: List<String> = listOf(
        "WhatsApp", "Instagram", "Telegram", "Messages",
        "Messenger", "Discord", "Slack", "Signal"
    )

    fun isSupported(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageToName.containsKey(packageName)
    }

    fun displayName(packageName: String?): String {
        if (packageName.isNullOrBlank()) return "Chat App"
        return packageToName[packageName] ?: "Chat App"
    }
}

object ScreenChatExtractor {

    private const val MAX_TREE_DEPTH = 26
    private const val MAX_TRAVERSED_NODES = 280
    private const val MAX_CONTEXT_MESSAGES = 8

    private val timeRegex = Regex("""^\d{1,2}:\d{2}(\s?[AaPp][Mm])?$""")
    private val pureCounterRegex = Regex("""^\d{1,4}$""")

    private val ignoredUiPhrases = setOf(
        "online", "offline", "typing...", "typing…", "recording audio...",
        "yesterday", "today", "message", "type a message", "send", "delivered",
        "seen", "read", "active now", "tap for more info", "end-to-end encrypted",
        "voice message", "missed voice call", "missed video call", "call",
        "video call", "search", "camera", "gallery", "back", "more options"
    )

    private val titleViewIdHints = listOf(
        "conversation_contact_name", "toolbar_title", "action_bar_title",
        "contact_name", "header_title", "thread_title", "chat_title", "title_text"
    )

    private val messageViewIdHints = listOf(
        "message_text", "msg_text", "message_body", "bubble", "chat_msg",
        "direct_message", "row_message", "text_message", "incoming", "outgoing"
    )

    fun extractFromAccessibilityTree(
        rootNode: AccessibilityNodeInfo?,
        packageName: String,
        screenWidthPx: Int,
        screenHeightPx: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ChatScreenContext? {
        if (rootNode == null || !SupportedChatApps.isSupported(packageName)) return null
        val collected = ArrayList<ExtractedUiNode>(64)
        collectNodes(
            node = rootNode,
            depth = 0,
            out = collected,
            recycleSelf = false
        )
        return extractFromNodes(
            nodes = collected,
            packageName = packageName,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            nowMs = nowMs
        )
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo,
        depth: Int,
        out: MutableList<ExtractedUiNode>,
        recycleSelf: Boolean
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= MAX_TRAVERSED_NODES) {
            if (recycleSelf) recycleCompat(node)
            return
        }

        try {
            if (node.isPassword) return

            val rawText = node.text?.toString()?.trim().orEmpty()
            val textToUse = if (rawText.isNotEmpty()) {
                rawText
            } else {
                node.contentDescription?.toString()?.trim().orEmpty()
            }

            if (textToUse.isNotEmpty() || node.isEditable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    out += ExtractedUiNode(
                        text = textToUse,
                        viewId = node.viewIdResourceName,
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom,
                        isEditable = node.isEditable,
                        isPassword = node.isPassword
                    )
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (out.size >= MAX_TRAVERSED_NODES) break
                val child = node.getChild(i) ?: continue
                collectNodes(
                    node = child,
                    depth = depth + 1,
                    out = out,
                    recycleSelf = true
                )
            }
        } finally {
            if (recycleSelf) recycleCompat(node)
        }
    }

    @Suppress("DEPRECATION")
    private fun recycleCompat(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching { node.recycle() }
        }
    }

    /**
     * Pure JVM-testable extraction logic that classifies contact header, incoming vs outgoing
     * bubbles, and filters timestamps / composer inputs / system UI labels.
     */
    fun extractFromNodes(
        nodes: List<ExtractedUiNode>,
        packageName: String,
        screenWidthPx: Int,
        screenHeightPx: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ChatScreenContext? {
        if (nodes.isEmpty() || screenWidthPx <= 0 || screenHeightPx <= 0) return null

        val headerCutoffY = (screenHeightPx * 0.16f).toInt()
        val editableBottomCutoffY = nodes
            .filter { it.isEditable && it.top > screenHeightPx * 0.35f }
            .minOfOrNull { it.top }
            ?: (screenHeightPx * 0.90f).toInt()

        var contactName: String? = null
        val candidates = ArrayList<Pair<ExtractedUiNode, ChatMessageLine>>()

        for (node in nodes) {
            if (node.isEditable || node.isPassword) continue
            val clean = node.text.trim()
            if (clean.length < 2) continue
            if (isNoiseText(clean)) continue

            val viewIdLower = node.viewId?.lowercase().orEmpty()

            // Identify chat header / contact name near top
            if (node.top < headerCutoffY) {
                if (contactName == null &&
                    (titleViewIdHints.any { viewIdLower.contains(it) } ||
                        (node.left < screenWidthPx * 0.65f && clean.length in 2..48))
                ) {
                    contactName = clean
                }
                continue
            }

            // Skip composer area & bottom navigation below input field
            if (node.bottom > editableBottomCutoffY + 8) continue

            // Skip narrow status/timestamp badges or duplicate short tokens
            if (node.width < screenWidthPx * 0.08f && clean.length <= 4) continue

            val sender = classifySender(
                node = node,
                viewIdLower = viewIdLower,
                screenWidthPx = screenWidthPx
            )
            candidates += node to ChatMessageLine(sender = sender, text = clean)
        }

        if (candidates.isEmpty()) return null

        // Sort top-to-bottom and deduplicate adjacent identical message bubbles
        val sorted = candidates
            .sortedWith(compareBy({ it.first.top }, { it.first.left }))
            .map { it.second }

        val deduped = ArrayList<ChatMessageLine>(sorted.size)
        for (item in sorted) {
            if (deduped.lastOrNull()?.text != item.text) {
                deduped += item
            }
        }

        val recent = deduped.takeLast(MAX_CONTEXT_MESSAGES)
        if (recent.isEmpty()) return null

        // Only consider context valid if at least one plausible conversational line exists
        val hasIncomingOrMessage = recent.any {
            it.sender == ChatMessageLine.SenderRole.THEM || it.sender == ChatMessageLine.SenderRole.UNKNOWN
        }
        if (!hasIncomingOrMessage) return null

        return ChatScreenContext(
            packageName = packageName,
            appDisplayName = SupportedChatApps.displayName(packageName),
            contactName = contactName,
            messages = recent,
            capturedAtMs = nowMs
        )
    }

    private fun classifySender(
        node: ExtractedUiNode,
        viewIdLower: String,
        screenWidthPx: Int
    ): ChatMessageLine.SenderRole {
        if (viewIdLower.contains("incoming") || viewIdLower.contains("received")) {
            return ChatMessageLine.SenderRole.THEM
        }
        if (viewIdLower.contains("outgoing") || viewIdLower.contains("sent")) {
            return ChatMessageLine.SenderRole.YOU
        }
        if (messageViewIdHints.any { viewIdLower.contains(it) }) {
            return if (node.centerX <= screenWidthPx * 0.52f) {
                ChatMessageLine.SenderRole.THEM
            } else {
                ChatMessageLine.SenderRole.YOU
            }
        }

        val leftRatio = node.left.toFloat() / screenWidthPx
        val rightRatio = node.right.toFloat() / screenWidthPx
        val centerRatio = node.centerX.toFloat() / screenWidthPx

        return when {
            leftRatio < 0.25f && rightRatio < 0.88f && centerRatio < 0.52f ->
                ChatMessageLine.SenderRole.THEM
            rightRatio > 0.72f && leftRatio > 0.16f && centerRatio > 0.50f ->
                ChatMessageLine.SenderRole.YOU
            else -> ChatMessageLine.SenderRole.UNKNOWN
        }
    }

    private fun isNoiseText(text: String): Boolean {
        val lower = text.lowercase().trim()
        if (lower in ignoredUiPhrases) return true
        if (timeRegex.matches(lower)) return true
        if (pureCounterRegex.matches(lower)) return true
        if (lower.startsWith("unread ") || lower.endsWith(" unread messages")) return true
        return false
    }
}
