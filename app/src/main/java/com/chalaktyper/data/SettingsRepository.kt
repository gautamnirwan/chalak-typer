package com.chalaktyper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chalak_typer_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val API_KEY_VALIDATED = booleanPreferencesKey("api_key_validated")
        val LAST_VALIDATION_LATENCY_MS = longPreferencesKey("last_validation_latency_ms")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val THINKING_LEVEL = stringPreferencesKey("thinking_level")
        val TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val AUTO_TRANSLATE_MODE = booleanPreferencesKey("auto_translate_mode")
        val PRESERVE_TONE_TRANSLATE = booleanPreferencesKey("preserve_tone_translate")
        val SCREEN_CONTEXT_ENABLED = booleanPreferencesKey("screen_context_enabled")
        val WORD_SUGGESTIONS_ENABLED = booleanPreferencesKey("word_suggestions_enabled")
        val SYNC_SYSTEM_USER_DICTIONARY = booleanPreferencesKey("sync_system_user_dictionary")
        val LEARN_TYPING_HISTORY = booleanPreferencesKey("learn_typing_history")
        val CLIPBOARD_HISTORY_ENABLED = booleanPreferencesKey("clipboard_history_enabled")
        val CUSTOM_TONES_JSON = stringPreferencesKey("custom_tones_json")
        val SHOW_NUMBERS_ROW = booleanPreferencesKey("show_numbers_row")
        val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
        val KEY_PREVIEW_POPUP = booleanPreferencesKey("key_preview_popup")
        val KEY_PRESS_SOUND = booleanPreferencesKey("key_press_sound")
        val HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
        val KEYBOARD_HEIGHT = stringPreferencesKey("keyboard_height")
        val KEYBOARD_HEIGHT_PERCENT = intPreferencesKey("keyboard_height_percent")
        val KEYBOARD_WIDTH_PERCENT = intPreferencesKey("keyboard_width_percent")
        val KEYBOARD_HORIZ_POS_PERCENT = intPreferencesKey("keyboard_horiz_pos_percent")
        val KEYBOARD_BOTTOM_OFFSET_DP = intPreferencesKey("keyboard_bottom_offset_dp")
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val THEME_ACCENT = stringPreferencesKey("theme_accent")
        val RECENT_EMOJIS_JSON = stringPreferencesKey("recent_emojis_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> mapPreferencesToSettings(prefs) }

    val settingsState: StateFlow<AppSettings> = settingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    private fun mapPreferencesToSettings(prefs: Preferences): AppSettings {
        val customTones = prefs[Keys.CUSTOM_TONES_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<CustomTonePrompt>>(raw) }.getOrNull()
        } ?: emptyList()

        val recentEmojis = prefs[Keys.RECENT_EMOJIS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: AppSettings.DEFAULT_RECENT_EMOJIS

        return AppSettings(
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty().trim(),
            apiKeyValidated = prefs[Keys.API_KEY_VALIDATED] ?: false,
            lastValidationLatencyMs = prefs[Keys.LAST_VALIDATION_LATENCY_MS] ?: 0L,
            selectedModel = GeminiModelOption.fromId(
                prefs[Keys.SELECTED_MODEL] ?: GeminiModelOption.GEMINI_4_HYDROGEN.modelId
            ),
            thinkingLevel = ThinkingLevelOption.fromApiValue(
                prefs[Keys.THINKING_LEVEL] ?: ThinkingLevelOption.LOW.apiValue
            ),
            targetLanguage = prefs[Keys.TARGET_LANGUAGE] ?: "Spanish",
            autoTranslateMode = prefs[Keys.AUTO_TRANSLATE_MODE] ?: false,
            preserveToneOnTranslate = prefs[Keys.PRESERVE_TONE_TRANSLATE] ?: true,
            screenContextEnabled = prefs[Keys.SCREEN_CONTEXT_ENABLED] ?: true,
            wordSuggestionsEnabled = prefs[Keys.WORD_SUGGESTIONS_ENABLED] ?: true,
            syncSystemUserDictionary = prefs[Keys.SYNC_SYSTEM_USER_DICTIONARY] ?: true,
            learnTypingHistory = prefs[Keys.LEARN_TYPING_HISTORY] ?: true,
            clipboardHistoryEnabled = prefs[Keys.CLIPBOARD_HISTORY_ENABLED] ?: true,
            customTones = customTones,
            showNumbersRow = prefs[Keys.SHOW_NUMBERS_ROW] ?: true,
            autoCapitalize = prefs[Keys.AUTO_CAPITALIZE] ?: true,
            keyPreviewPopup = prefs[Keys.KEY_PREVIEW_POPUP] ?: true,
            keyPressSound = prefs[Keys.KEY_PRESS_SOUND] ?: false,
            hapticStrength = HapticStrength.fromName(
                prefs[Keys.HAPTIC_STRENGTH] ?: HapticStrength.MEDIUM.name
            ),
            keyboardHeight = run {
                val fallbackPreset = KeyboardHeightOption.fromName(
                    prefs[Keys.KEYBOARD_HEIGHT] ?: KeyboardHeightOption.NORMAL.name
                )
                val pct = prefs[Keys.KEYBOARD_HEIGHT_PERCENT] ?: fallbackPreset.heightPercent
                KeyboardHeightOption.closestForPercent(pct)
            },
            keyboardHeightPercent = (
                prefs[Keys.KEYBOARD_HEIGHT_PERCENT]
                    ?: KeyboardHeightOption.fromName(prefs[Keys.KEYBOARD_HEIGHT] ?: KeyboardHeightOption.NORMAL.name).heightPercent
                ).coerceIn(AppSettings.MIN_HEIGHT_PERCENT, AppSettings.MAX_HEIGHT_PERCENT),
            keyboardWidthPercent = (prefs[Keys.KEYBOARD_WIDTH_PERCENT] ?: AppSettings.DEFAULT_WIDTH_PERCENT)
                .coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT),
            keyboardHorizontalPositionPercent = (prefs[Keys.KEYBOARD_HORIZ_POS_PERCENT] ?: AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT)
                .coerceIn(0, 100),
            keyboardBottomOffsetDp = (prefs[Keys.KEYBOARD_BOTTOM_OFFSET_DP] ?: AppSettings.DEFAULT_BOTTOM_OFFSET_DP)
                .coerceIn(0, AppSettings.MAX_BOTTOM_OFFSET_DP),
            appearanceMode = AppearanceMode.fromName(
                prefs[Keys.APPEARANCE_MODE] ?: AppearanceMode.DARK.name
            ),
            themeAccent = KeyboardThemeAccent.fromName(
                prefs[Keys.THEME_ACCENT] ?: KeyboardThemeAccent.KEYFLOW_BLUE.name
            ),
            recentEmojis = recentEmojis
        )
    }

    suspend fun saveApiKey(apiKey: String, validated: Boolean = false) {
        val sanitized = apiKey.trim()
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = sanitized
            prefs[Keys.API_KEY_VALIDATED] = if (sanitized.isBlank()) false else validated
            if (!validated) {
                prefs[Keys.LAST_VALIDATION_LATENCY_MS] = 0L
            }
        }
    }

    suspend fun setApiKeyValidated(validated: Boolean, latencyMs: Long = 0L) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.API_KEY_VALIDATED] = validated
            prefs[Keys.LAST_VALIDATION_LATENCY_MS] = if (validated) latencyMs else 0L
        }
    }

    suspend fun setSelectedModel(model: GeminiModelOption) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_MODEL] = model.modelId
            val currentThinking = ThinkingLevelOption.fromApiValue(
                prefs[Keys.THINKING_LEVEL] ?: ThinkingLevelOption.LOW.apiValue
            )
            if (currentThinking == ThinkingLevelOption.MINIMAL && !model.supportsMinimalThinking) {
                prefs[Keys.THINKING_LEVEL] = ThinkingLevelOption.LOW.apiValue
            }
        }
    }

    suspend fun setThinkingLevel(level: ThinkingLevelOption) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THINKING_LEVEL] = level.apiValue
        }
    }

    suspend fun setTargetLanguage(language: String) {
        val clean = language.trim()
        if (clean.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TARGET_LANGUAGE] = clean
        }
    }

    suspend fun setAutoTranslateMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_TRANSLATE_MODE] = enabled
        }
    }

    suspend fun setPreserveToneOnTranslate(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PRESERVE_TONE_TRANSLATE] = enabled
        }
    }

    suspend fun setScreenContextEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SCREEN_CONTEXT_ENABLED] = enabled
        }
    }

    suspend fun setWordSuggestionsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WORD_SUGGESTIONS_ENABLED] = enabled }
    }

    suspend fun setSyncSystemUserDictionary(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SYNC_SYSTEM_USER_DICTIONARY] = enabled }
    }

    suspend fun setLearnTypingHistory(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LEARN_TYPING_HISTORY] = enabled }
    }

    suspend fun setClipboardHistoryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CLIPBOARD_HISTORY_ENABLED] = enabled }
    }

    suspend fun addOrUpdateCustomTone(
        id: String? = null,
        name: String,
        emoji: String,
        instruction: String
    ) {
        val cleanName = name.trim()
        val cleanInstruction = instruction.trim()
        if (cleanName.isEmpty() || cleanInstruction.isEmpty()) return

        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TONES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CustomTonePrompt>>(raw) }.getOrNull()
            }.orEmpty().toMutableList()

            val cleanEmoji = emoji.trim().ifEmpty { "✨" }
            val existingIdx = id?.let { targetId -> current.indexOfFirst { it.id == targetId } } ?: -1
            if (existingIdx >= 0) {
                current[existingIdx] = current[existingIdx].copy(
                    name = cleanName,
                    emoji = cleanEmoji,
                    instruction = cleanInstruction
                )
            } else {
                current.add(
                    CustomTonePrompt(
                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                        name = cleanName,
                        emoji = cleanEmoji,
                        instruction = cleanInstruction,
                        isBuiltin = false
                    )
                )
            }
            prefs[Keys.CUSTOM_TONES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun deleteCustomTone(id: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_TONES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CustomTonePrompt>>(raw) }.getOrNull()
            }.orEmpty().filterNot { it.id == id }
            prefs[Keys.CUSTOM_TONES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun setShowNumbersRow(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_NUMBERS_ROW] = enabled }
    }

    suspend fun setAutoCapitalize(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
    }

    suspend fun setKeyPreviewPopup(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEY_PREVIEW_POPUP] = enabled }
    }

    suspend fun setKeyPressSound(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEY_PRESS_SOUND] = enabled }
    }

    suspend fun setHapticStrength(strength: HapticStrength) {
        context.settingsDataStore.edit { it[Keys.HAPTIC_STRENGTH] = strength.name }
    }

    suspend fun setKeyboardHeight(height: KeyboardHeightOption) {
        context.settingsDataStore.edit {
            it[Keys.KEYBOARD_HEIGHT] = height.name
            it[Keys.KEYBOARD_HEIGHT_PERCENT] = height.heightPercent
        }
    }

    suspend fun setKeyboardHeightPercent(percent: Int) {
        val clamped = percent.coerceIn(AppSettings.MIN_HEIGHT_PERCENT, AppSettings.MAX_HEIGHT_PERCENT)
        context.settingsDataStore.edit {
            it[Keys.KEYBOARD_HEIGHT_PERCENT] = clamped
            it[Keys.KEYBOARD_HEIGHT] = KeyboardHeightOption.closestForPercent(clamped).name
        }
    }

    suspend fun setKeyboardWidthPercent(percent: Int) {
        val clamped = percent.coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT)
        context.settingsDataStore.edit { it[Keys.KEYBOARD_WIDTH_PERCENT] = clamped }
    }

    suspend fun setKeyboardHorizontalPositionPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        context.settingsDataStore.edit { it[Keys.KEYBOARD_HORIZ_POS_PERCENT] = clamped }
    }

    suspend fun setKeyboardBottomOffsetDp(offsetDp: Int) {
        val clamped = offsetDp.coerceIn(0, AppSettings.MAX_BOTTOM_OFFSET_DP)
        context.settingsDataStore.edit { it[Keys.KEYBOARD_BOTTOM_OFFSET_DP] = clamped }
    }

    suspend fun setKeyboardDimensionsAndPosition(
        heightPercent: Int,
        widthPercent: Int,
        horizontalPositionPercent: Int,
        bottomOffsetDp: Int
    ) {
        val clampedH = heightPercent.coerceIn(AppSettings.MIN_HEIGHT_PERCENT, AppSettings.MAX_HEIGHT_PERCENT)
        val clampedW = widthPercent.coerceIn(AppSettings.MIN_WIDTH_PERCENT, AppSettings.MAX_WIDTH_PERCENT)
        val clampedX = horizontalPositionPercent.coerceIn(0, 100)
        val clampedY = bottomOffsetDp.coerceIn(0, AppSettings.MAX_BOTTOM_OFFSET_DP)
        context.settingsDataStore.edit {
            it[Keys.KEYBOARD_HEIGHT] = KeyboardHeightOption.closestForPercent(clampedH).name
            it[Keys.KEYBOARD_HEIGHT_PERCENT] = clampedH
            it[Keys.KEYBOARD_WIDTH_PERCENT] = clampedW
            it[Keys.KEYBOARD_HORIZ_POS_PERCENT] = clampedX
            it[Keys.KEYBOARD_BOTTOM_OFFSET_DP] = clampedY
        }
    }

    suspend fun resetKeyboardLayout() {
        setKeyboardDimensionsAndPosition(
            heightPercent = AppSettings.DEFAULT_HEIGHT_PERCENT,
            widthPercent = AppSettings.DEFAULT_WIDTH_PERCENT,
            horizontalPositionPercent = AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT,
            bottomOffsetDp = AppSettings.DEFAULT_BOTTOM_OFFSET_DP
        )
    }

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        context.settingsDataStore.edit { it[Keys.APPEARANCE_MODE] = mode.name }
    }

    suspend fun setThemeAccent(accent: KeyboardThemeAccent) {
        context.settingsDataStore.edit { it[Keys.THEME_ACCENT] = accent.name }
    }

    suspend fun recordRecentEmoji(emoji: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_EMOJIS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            }?.toMutableList() ?: AppSettings.DEFAULT_RECENT_EMOJIS.toMutableList()
            current.remove(emoji)
            current.add(0, emoji)
            val trimmed = current.take(24)
            prefs[Keys.RECENT_EMOJIS_JSON] = json.encodeToString(trimmed)
        }
    }
}
