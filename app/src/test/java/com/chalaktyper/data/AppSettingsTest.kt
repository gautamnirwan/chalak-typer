package com.chalaktyper.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun `default model is Gemini 4 Hydrogen and thinking level resolves safely`() {
        val defaults = AppSettings()
        assertEquals(GeminiModelOption.GEMINI_4_HYDROGEN, defaults.selectedModel)
        assertEquals(AppearanceMode.DARK, defaults.appearanceMode)
        assertTrue(defaults.preserveToneOnTranslate)
        assertEquals("low", ThinkingLevelOption.MINIMAL.resolveForModel(GeminiModelOption.GEMINI_4_HYDROGEN))
        assertEquals("minimal", ThinkingLevelOption.MINIMAL.resolveForModel(GeminiModelOption.GEMINI_3_5_FLASH_LITE))
    }

    @Test
    fun `allTones combines 6 builtin tones with user custom tones`() {
        val custom = CustomTonePrompt(
            id = "custom_1",
            name = "Executive",
            emoji = "📌",
            instruction = "Make it concise for executives."
        )
        val settings = AppSettings(customTones = listOf(custom))
        assertEquals(7, settings.allTones.size)
        assertTrue(settings.allTones.last() == custom)
    }
}
