package com.chalaktyper.ime

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.chalaktyper.ChalakApplication
import com.chalaktyper.data.SettingsRepository

/**
 * Reads visible chat messages solely from supported messaging apps (WhatsApp, Instagram,
 * Telegram, Messages, etc.) when explicitly enabled by the user, keeping only ephemeral
 * in-memory context for Smart Reply suggestions.
 */
class ScreenContextAccessibilityService : AccessibilityService() {

    private lateinit var settingsRepository: SettingsRepository
    private val handler = Handler(Looper.getMainLooper())
    private var pendingExtractRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        settingsRepository = (applicationContext as ChalakApplication).container.settingsRepository
        ScreenContextStore.setServiceConnected(true)
        scheduleExtraction()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (!::settingsRepository.isInitialized) return

        val settings = settingsRepository.settingsState.value
        if (!settings.screenContextEnabled) {
            ScreenContextStore.clear()
            return
        }

        val eventPkg = event.packageName?.toString()
        if (eventPkg != null && !SupportedChatApps.isSupported(eventPkg)) {
            // Clear stale chat context when user switches into non-chat apps (e.g., banking/browser)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                ScreenContextStore.clear()
            }
            return
        }

        scheduleExtraction()
    }

    private fun scheduleExtraction() {
        pendingExtractRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { extractActiveChatWindow() }
        pendingExtractRunnable = runnable
        handler.postDelayed(runnable, DEBOUNCE_MS)
    }

    private fun extractActiveChatWindow() {
        if (!::settingsRepository.isInitialized || !settingsRepository.settingsState.value.screenContextEnabled) {
            ScreenContextStore.clear()
            return
        }

        val (targetRoot, targetPackage) = findTargetChatRoot()
        if (targetRoot == null || targetPackage == null) {
            return
        }

        val metrics = resources.displayMetrics
        val extracted = AccessibilityChatTreeReader.extractFromAccessibilityTree(
            rootNode = targetRoot,
            packageName = targetPackage,
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels
        )

        if (extracted != null) {
            ScreenContextStore.updateContext(extracted)
        }
    }

    private fun findTargetChatRoot(): Pair<AccessibilityNodeInfo?, String?> {
        // Inspect interactive windows so we still locate WhatsApp/Insta/Telegram even when IME window is focused
        val appWindowRoots = windows.orEmpty()
            .asSequence()
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { window ->
                val root = window.root ?: return@mapNotNull null
                val pkg = root.packageName?.toString()
                if (SupportedChatApps.isSupported(pkg)) {
                    root to pkg
                } else {
                    null
                }
            }
            .firstOrNull()

        if (appWindowRoots != null) {
            return appWindowRoots
        }

        val activeRoot = rootInActiveWindow ?: return null to null
        val pkg = activeRoot.packageName?.toString()
        return if (SupportedChatApps.isSupported(pkg)) {
            activeRoot to pkg
        } else {
            null to null
        }
    }

    override fun onInterrupt() {
        pendingExtractRunnable?.let { handler.removeCallbacks(it) }
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingExtractRunnable?.let { handler.removeCallbacks(it) }
        ScreenContextStore.setServiceConnected(false)
    }

    companion object {
        private const val DEBOUNCE_MS = 220L
    }
}
