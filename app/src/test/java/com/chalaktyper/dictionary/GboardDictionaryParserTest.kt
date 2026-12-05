package com.chalaktyper.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GboardDictionaryParserTest {

    @Test
    fun `parses Gboard plain TSV text with shortcuts and comments`() {
        val sample = """
            # Gboard Dictionary version:1
            # Gboard Dictionary format:shortcut	word	language_tag	pos_tag
            omw	On my way!	en	
            	Chalak	*	
            addr	221B Baker Street	en_US	
            	Chalak	*	
        """.trimIndent()

        val entries = GboardDictionaryParser.parseFromStream(
            ByteArrayInputStream(sample.toByteArray(StandardCharsets.UTF_8)),
            fileNameHint = "dictionary.txt"
        )

        assertEquals(3, entries.size)
        assertEquals("On my way!", entries[0].word)
        assertEquals("omw", entries[0].shortcut)
        assertEquals("en", entries[0].locale)

        assertEquals("Chalak", entries[1].word)
        assertNull(entries[1].shortcut)
        assertNull(entries[1].locale)

        assertEquals("221B Baker Street", entries[2].word)
        assertEquals("addr", entries[2].shortcut)
    }

    @Test
    fun `parses Gboard zip export containing dictionary txt`() {
        val tsv = """
            # Gboard Dictionary version:2
            brb	Be right back	en	
            	Hinglish	*	
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("dictionary.txt"))
            zos.write(tsv.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val entries = GboardDictionaryParser.parseFromStream(
            ByteArrayInputStream(baos.toByteArray()),
            fileNameHint = "PersonalDictionary.zip"
        )

        assertEquals(2, entries.size)
        assertTrue(entries.any { it.shortcut == "brb" && it.word == "Be right back" })
        assertTrue(entries.any { it.word == "Hinglish" && it.shortcut == null })
    }
}
