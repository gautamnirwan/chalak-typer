package com.chalaktyper.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardHistoryEngineTest {

    @Test
    fun `deduplicates identical clips promotes latest and keeps pinned status`() {
        var clock = 1_000L
        val engine = ClipboardHistoryEngine(clockMs = { clock })

        assertTrue(engine.addClip("First clip", clock))
        clock += 100L
        assertTrue(engine.addClip("Second clip", clock))

        val firstId = engine.sortedClips().last().id
        assertTrue(engine.togglePin(firstId))

        clock += 100L
        assertTrue(engine.addClip("Second clip", clock))

        val ordered = engine.sortedClips()
        assertEquals(2, ordered.size)
        // Pinned item remains first even after re-copying an unpinned clip
        assertEquals("First clip", ordered[0].text)
        assertTrue(ordered[0].isPinned)
        assertEquals("Second clip", ordered[1].text)
    }

    @Test
    fun `clearUnpinned keeps pinned items and ignores blanks`() {
        val engine = ClipboardHistoryEngine()
        assertFalse(engine.addClip("   "))
        assertTrue(engine.addClip("Keep me", 10L))
        assertTrue(engine.addClip("Temp clip", 20L))

        val keepId = engine.sortedClips().first { it.text == "Keep me" }.id
        assertTrue(engine.togglePin(keepId))

        assertTrue(engine.clearUnpinned())
        val remaining = engine.sortedClips()
        assertEquals(1, remaining.size)
        assertEquals("Keep me", remaining.first().text)
    }

    @Test
    fun `enforces unpinned capacity limit while keeping newest`() {
        val engine = ClipboardHistoryEngine()
        for (i in 1..(ClipboardHistoryEngine.MAX_UNPINNED_CLIPS + 5)) {
            assertTrue(engine.addClip("Clip #$i", i.toLong()))
        }

        val clips = engine.sortedClips()
        assertEquals(ClipboardHistoryEngine.MAX_UNPINNED_CLIPS, clips.size)
        assertEquals("Clip #${ClipboardHistoryEngine.MAX_UNPINNED_CLIPS + 5}", clips.first().text)
    }
}
