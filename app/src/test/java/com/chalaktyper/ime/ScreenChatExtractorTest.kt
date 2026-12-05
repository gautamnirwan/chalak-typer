package com.chalaktyper.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenChatExtractorTest {

    @Test
    fun `extracts contact header and incoming vs outgoing bubbles for WhatsApp`() {
        val nodes = listOf(
            // Top header contact name
            ExtractedUiNode(
                text = "Maya Lin",
                viewId = "com.whatsapp:id/conversation_contact_name",
                left = 180, top = 90, right = 500, bottom = 160,
                isEditable = false, isPassword = false
            ),
            // Outgoing message (right side)
            ExtractedUiNode(
                text = "Hey Maya, wrapping up the build now",
                viewId = "com.whatsapp:id/message_text",
                left = 260, top = 700, right = 1020, bottom = 820,
                isEditable = false, isPassword = false
            ),
            // Timestamp noise
            ExtractedUiNode(
                text = "10:41 AM",
                viewId = "com.whatsapp:id/date",
                left = 840, top = 825, right = 1010, bottom = 860,
                isEditable = false, isPassword = false
            ),
            // Incoming message (left side)
            ExtractedUiNode(
                text = "Awesome! Did you send the Q4 release notes to the mobile team yet?",
                viewId = "com.whatsapp:id/message_text",
                left = 60, top = 900, right = 820, bottom = 1040,
                isEditable = false, isPassword = false
            ),
            // Editable message composer box (must be ignored)
            ExtractedUiNode(
                text = "Type a message",
                viewId = "com.whatsapp:id/entry",
                left = 140, top = 1400, right = 900, bottom = 1520,
                isEditable = true, isPassword = false
            )
        )

        val context = ScreenChatExtractor.extractFromNodes(
            nodes = nodes,
            packageName = "com.whatsapp",
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            nowMs = 1000L
        )

        assertNotNull(context)
        assertEquals("WhatsApp", context!!.appDisplayName)
        assertEquals("Maya Lin", context.contactName)
        assertEquals(2, context.messages.size)
        assertEquals(ChatMessageLine.SenderRole.YOU, context.messages[0].sender)
        assertEquals(ChatMessageLine.SenderRole.THEM, context.messages[1].sender)
        assertEquals(
            "Awesome! Did you send the Q4 release notes to the mobile team yet?",
            context.latestIncomingMessage
        )
    }

    @Test
    fun `ignores password nodes and unsupported packages`() {
        val secretNodes = listOf(
            ExtractedUiNode(
                text = "secret-password",
                viewId = null,
                left = 50, top = 600, right = 700, bottom = 700,
                isEditable = false, isPassword = true
            )
        )

        val result = ScreenChatExtractor.extractFromNodes(
            nodes = secretNodes,
            packageName = "com.instagram.android",
            screenWidthPx = 1080,
            screenHeightPx = 2400
        )
        assertNull(result)
        assertTrue(SupportedChatApps.isSupported("org.telegram.messenger"))
        assertTrue(SupportedChatApps.isSupported("com.instagram.android"))
    }

    @Test
    fun `formatForGeminiPrompt includes app name, chat contact, and turns`() {
        val ctx = ChatScreenContext(
            packageName = "org.telegram.messenger",
            appDisplayName = "Telegram",
            contactName = "Alex",
            messages = listOf(
                ChatMessageLine(ChatMessageLine.SenderRole.YOU, "Are we still on for lunch?"),
                ChatMessageLine(ChatMessageLine.SenderRole.THEM, "Yes! Meet at 1 PM near the station?")
            )
        )

        val formatted = ctx.formatForGeminiPrompt()
        assertTrue(formatted.contains("App: Telegram | Chat: Alex"))
        assertTrue(formatted.contains("[You]: Are we still on for lunch?"))
        assertTrue(formatted.contains("[Them]: Yes! Meet at 1 PM near the station?"))
    }
}
