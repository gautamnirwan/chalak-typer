package com.chalaktyper.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSuggestionEngineTest {

    @Test
    fun `surfaces Gboard shortcut match first on shortcut prefix`() {
        val engine = WordSuggestionEngine(
            initialGboardEntries = listOf(
                DictionaryEntry(word = "On my way!", shortcut = "omw"),
                DictionaryEntry(word = "omnibus")
            )
        )

        val suggestions = engine.suggest(
            prefix = "omw",
            previousWord = null,
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )

        assertTrue(suggestions.isNotEmpty())
        assertEquals("On my way!", suggestions.first().insertWord)
        assertEquals(SuggestionSource.SHORTCUT, suggestions.first().source)
        assertTrue(suggestions.first().isShortcutMatch)
    }

    @Test
    fun `learns word frequency and next-word bigrams while preserving prefix case`() {
        var now = 1_000_000L
        val engine = WordSuggestionEngine(clockMs = { now })

        engine.recordWord("ChalakTyper")
        now += 1000L
        engine.recordWord("ChalakTyper")
        now += 1000L
        engine.recordWord("Biryani", previousRawWord = "eating")

        val prefixHits = engine.suggest(
            prefix = "cha",
            previousWord = null,
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )
        assertEquals("ChalakTyper", prefixHits.first().insertWord)

        val nextHits = engine.suggest(
            prefix = "",
            previousWord = "eating",
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )
        assertTrue(nextHits.any { it.insertWord.equals("biryani", ignoreCase = true) })

        val capPrefix = engine.suggest(
            prefix = "Hel",
            previousWord = null,
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )
        assertTrue(capPrefix.any { it.insertWord == "Hello" })
    }

    @Test
    fun `refuses to learn OTPs URLs emails and API keys`() {
        val engine = WordSuggestionEngine()
        assertFalse(engine.recordWord("492817"))
        assertFalse(engine.recordWord("https://example.com"))
        assertFalse(engine.recordWord("user@example.com"))
        assertFalse(engine.recordWord("AQ.Ab8RN6SecretKeyValue"))
        assertFalse(engine.recordWord("a"))
        assertTrue(engine.recordWord("Namaste"))
        assertEquals(1 to 0, engine.statsCounts())
    }

    @Test
    fun `merges Android system UserDictionary words into suggestions`() {
        val engine = WordSuggestionEngine(
            initialSystemEntries = listOf(
                DictionaryEntry(word = "Nirwan", frequency = 250)
            )
        )

        val hits = engine.suggest(
            prefix = "nir",
            previousWord = null,
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )
        assertEquals("Nirwan", hits.first().insertWord)
        assertEquals(SuggestionSource.SYSTEM_DICTIONARY, hits.first().source)
    }

    @Test
    fun `offers light one-edit typo correction when prefix misses`() {
        val engine = WordSuggestionEngine()
        val hits = engine.suggest(
            prefix = "tomorow",
            previousWord = null,
            useSystemDict = true,
            useGboardImport = true,
            useHistory = true,
            maxResults = 3
        )
        assertTrue(hits.any { it.insertWord == "tomorrow" })
    }
}
