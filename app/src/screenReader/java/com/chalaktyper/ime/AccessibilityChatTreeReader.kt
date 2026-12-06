package com.chalaktyper.ime

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Traverses live AccessibilityNodeInfo window trees inside the optional screenReader flavor
 * and forwards extracted text nodes into the shared [ScreenChatExtractor].
 */
object AccessibilityChatTreeReader {

    private const val MAX_TREE_DEPTH = 26
    private const val MAX_TRAVERSED_NODES = 280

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
        return ScreenChatExtractor.extractFromNodes(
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
}
