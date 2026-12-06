package com.chalaktyper.data

import kotlinx.serialization.Serializable

/**
 * Supported Gemini models on the Interactions API.
 * Replaces deprecated gemini-2.5-flash with gemini-4-hydrogen as default.
 */
enum class GeminiModelOption(
    val modelId: String,
    val displayName: String,
    val subtitle: String,
    val supportsMinimalThinking: Boolean
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        subtitle = "Recommended · Fast frontier intelligence",
        supportsMinimalThinking = false
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        subtitle = "Ultra-fast · Lowest latency & cost",
        supportsMinimalThinking = true
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        subtitle = "High intelligence Flash model",
        supportsMinimalThinking = false
    ),
    GEMINI_4_NEON(
        modelId = "gemini-4-neon",
        displayName = "Gemini 4 Neon",
        subtitle = "Paid tier · Frontier end-to-end quality",
        supportsMinimalThinking = false
    );

    companion object {
        fun fromId(id: String): GeminiModelOption =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_4_HYDROGEN
    }
}

enum class ThinkingLevelOption(val apiValue: String, val label: String) {
    MINIMAL("minimal", "Minimal (Flash-Lite)"),
    LOW("low", "Low (Fastest for Hydrogen)"),
    MEDIUM("medium", "Medium (Balanced)");

    fun resolveForModel(model: GeminiModelOption): String {
        if (this == MINIMAL && !model.supportsMinimalThinking) {
            return LOW.apiValue
        }
        return apiValue
    }

    companion object {
        fun fromApiValue(value: String): ThinkingLevelOption =
            entries.firstOrNull { it.apiValue == value } ?: LOW
    }
}

enum class BuiltinTone(
    val id: String,
    val label: String,
    val emoji: String,
    val instruction: String
) {
    PROFESSIONAL(
        id = "builtin_professional",
        label = "Professional",
        emoji = "💼",
        instruction = "Rewrite in a clear, confident, polished professional business tone while keeping the exact core message."
    ),
    CASUAL(
        id = "builtin_casual",
        label = "Casual",
        emoji = "😎",
        instruction = "Rewrite in a relaxed, natural, friendly conversational tone as if texting a close friend."
    ),
    POLITE(
        id = "builtin_polite",
        label = "Polite",
        emoji = "🤝",
        instruction = "Rewrite to be warm, courteous, respectful, and considerate without sounding overly stiff."
    ),
    SHORTEN(
        id = "builtin_shorten",
        label = "Shorten",
        emoji = "✂️",
        instruction = "Make the text significantly more concise and direct while keeping every essential detail and the original intent."
    ),
    FUNNY(
        id = "builtin_funny",
        label = "Funny",
        emoji = "😄",
        instruction = "Rewrite with lighthearted wit, charm, and humor while keeping the original intent intact."
    ),
    SARCASTIC(
        id = "builtin_sarcastic",
        label = "Sarcastic",
        emoji = "🙃",
        instruction = "Rewrite with playful, dry, witty sarcasm while keeping the underlying point recognizable."
    );

    fun toTonePrompt(): CustomTonePrompt = CustomTonePrompt(
        id = id,
        name = label,
        emoji = emoji,
        instruction = instruction,
        isBuiltin = true
    )
}

@Serializable
data class CustomTonePrompt(
    val id: String,
    val name: String,
    val emoji: String = "✨",
    val instruction: String,
    val isBuiltin: Boolean = false
)

enum class KeyboardHeightOption(val label: String, val keyHeightDp: Int, val heightPercent: Int) {
    COMPACT("Compact", 44, 88),
    NORMAL("Normal", 50, 100),
    TALL("Tall", 56, 115);

    companion object {
        fun fromName(name: String): KeyboardHeightOption =
            entries.firstOrNull { it.name == name } ?: NORMAL

        fun closestForPercent(percent: Int): KeyboardHeightOption = when {
            percent <= 93 -> COMPACT
            percent >= 108 -> TALL
            else -> NORMAL
        }
    }
}

enum class HapticStrength(val label: String, val durationMs: Long, val amplitude: Int) {
    OFF("Off", 0L, 0),
    LIGHT("Light", 10L, 55),
    MEDIUM("Medium", 18L, 110),
    STRONG("Strong", 28L, 190);

    companion object {
        fun fromName(name: String): HapticStrength =
            entries.firstOrNull { it.name == name } ?: LIGHT
    }
}

enum class AppearanceMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromName(name: String): AppearanceMode =
            entries.firstOrNull { it.name == name } ?: DARK
    }
}

enum class KeyboardThemeAccent(
    val label: String,
    val primaryHex: Int,
    val primarySoftHex: Int,
    val secondaryHex: Int
) {
    KEYFLOW_BLUE(
        label = "Ocean Blue",
        primaryHex = 0xFF5B9DFF.toInt(),
        primarySoftHex = 0x335B9DFF,
        secondaryHex = 0xFF6FC298.toInt()
    ),
    CYBER_TEAL(
        label = "Cyber Teal",
        primaryHex = 0xFF2DD4BF.toInt(),
        primarySoftHex = 0x332DD4BF,
        secondaryHex = 0xFF38BDF8.toInt()
    ),
    MIDNIGHT_VIOLET(
        label = "Midnight Violet",
        primaryHex = 0xFFA78BFA.toInt(),
        primarySoftHex = 0x33A78BFA,
        secondaryHex = 0xFFF472B6.toInt()
    ),
    AMBER_CARBON(
        label = "Amber Carbon",
        primaryHex = 0xFFDFB66A.toInt(),
        primarySoftHex = 0x33DFB66A,
        secondaryHex = 0xFF6FC298.toInt()
    );

    companion object {
        fun fromName(name: String): KeyboardThemeAccent =
            entries.firstOrNull { it.name == name } ?: KEYFLOW_BLUE
    }
}

data class TargetLanguageOption(
    val name: String,
    val nativeLabel: String,
    val flag: String
) {
    companion object {
        val supportedLanguages: List<TargetLanguageOption> = listOf(
            TargetLanguageOption("Spanish", "Español", "🇪🇸"),
            TargetLanguageOption("French", "Français", "🇫🇷"),
            TargetLanguageOption("German", "Deutsch", "🇩🇪"),
            TargetLanguageOption("Hindi", "हिन्दी", "🇮🇳"),
            TargetLanguageOption("Hinglish", "Hinglish", "🇮🇳"),
            TargetLanguageOption("Japanese", "日本語", "🇯🇵"),
            TargetLanguageOption("Korean", "한국어", "🇰🇷"),
            TargetLanguageOption("Chinese (Simplified)", "简体中文", "🇨🇳"),
            TargetLanguageOption("Portuguese", "Português", "🇧🇷"),
            TargetLanguageOption("Italian", "Italiano", "🇮🇹"),
            TargetLanguageOption("Arabic", "العربية", "🇸🇦"),
            TargetLanguageOption("Russian", "Русский", "🇷🇺"),
            TargetLanguageOption("Dutch", "Nederlands", "🇳🇱"),
            TargetLanguageOption("Turkish", "Türkçe", "🇹🇷"),
            TargetLanguageOption("Indonesian", "Bahasa Indonesia", "🇮🇩"),
            TargetLanguageOption("English", "English", "🇺🇸")
        )
    }
}

data class AppSettings(
    val geminiApiKey: String = "",
    val apiKeyValidated: Boolean = false,
    val lastValidationLatencyMs: Long = 0L,
    val selectedModel: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val targetLanguage: String = "Spanish",
    val autoTranslateMode: Boolean = false,
    val preserveToneOnTranslate: Boolean = true,
    val screenContextEnabled: Boolean = true,
    val wordSuggestionsEnabled: Boolean = true,
    val syncSystemUserDictionary: Boolean = true,
    val learnTypingHistory: Boolean = true,
    val clipboardHistoryEnabled: Boolean = true,
    val customTones: List<CustomTonePrompt> = emptyList(),
    val showNumbersRow: Boolean = true,
    val autoCapitalize: Boolean = true,
    val keyPreviewPopup: Boolean = true,
    val keyPressSound: Boolean = false,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val keyboardHeight: KeyboardHeightOption = KeyboardHeightOption.NORMAL,
    val keyboardHeightPercent: Int = DEFAULT_HEIGHT_PERCENT,
    val keyboardWidthPercent: Int = DEFAULT_WIDTH_PERCENT,
    val keyboardHorizontalPositionPercent: Int = DEFAULT_HORIZONTAL_POS_PERCENT,
    val keyboardBottomOffsetDp: Int = DEFAULT_BOTTOM_OFFSET_DP,
    val appearanceMode: AppearanceMode = AppearanceMode.DARK,
    val themeAccent: KeyboardThemeAccent = KeyboardThemeAccent.KEYFLOW_BLUE,
    val recentEmojis: List<String> = DEFAULT_RECENT_EMOJIS
) {
    val allTones: List<CustomTonePrompt>
        get() = BuiltinTone.entries.map { it.toTonePrompt() } + customTones

    val hasApiKey: Boolean
        get() = geminiApiKey.isNotBlank()

    companion object {
        const val MIN_HEIGHT_PERCENT = 75
        const val MAX_HEIGHT_PERCENT = 135
        const val DEFAULT_HEIGHT_PERCENT = 100

        const val MIN_WIDTH_PERCENT = 70
        const val MAX_WIDTH_PERCENT = 100
        const val DEFAULT_WIDTH_PERCENT = 100

        const val DEFAULT_HORIZONTAL_POS_PERCENT = 50
        const val MAX_BOTTOM_OFFSET_DP = 100
        const val DEFAULT_BOTTOM_OFFSET_DP = 0

        val DEFAULT_RECENT_EMOJIS = listOf(
            "😀", "😂", "🥹", "😍", "🙏", "👍", "🔥", "✨",
            "🎉", "❤️", "🤔", "😎", "👏", "💯", "🚀", "🙌"
        )
    }
}
