package com.chalaktyper.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chalaktyper.BuildConfig
import com.chalaktyper.ChalakApplication
import com.chalaktyper.ai.GeminiResult
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.AppearanceMode
import com.chalaktyper.data.GeminiModelOption
import com.chalaktyper.data.HapticStrength
import com.chalaktyper.data.KeyboardHeightOption
import com.chalaktyper.data.KeyboardThemeAccent
import com.chalaktyper.data.ThinkingLevelOption
import com.chalaktyper.dictionary.DictionaryStats
import com.chalaktyper.ime.ChalakInputMethodService
import com.chalaktyper.ime.ScreenContextStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImeSystemStatus(
    val isKeyboardEnabled: Boolean = false,
    val isKeyboardSelected: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isScreenReaderEnabled: Boolean = false
) {
    val completedStepsCount: Int
        get() = listOf(isKeyboardEnabled, isKeyboardSelected, hasMicPermission).count { it }
}

sealed interface ApiValidationState {
    data object Idle : ApiValidationState
    data object Testing : ApiValidationState
    data class Valid(val latencyMs: Long, val modelId: String) : ApiValidationState
    data class Invalid(val message: String) : ApiValidationState
}

sealed interface GboardImportFeedback {
    data object Idle : GboardImportFeedback
    data object Importing : GboardImportFeedback
    data class Done(val message: String, val isError: Boolean) : GboardImportFeedback
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as ChalakApplication).container
    private val settingsRepository = container.settingsRepository
    private val geminiService = container.geminiService
    private val wordRepository = container.wordRepository
    private val clipboardHistoryManager = container.clipboardHistoryManager

    val settings: StateFlow<AppSettings> = settingsRepository.settingsState
    val dictionaryStats: StateFlow<DictionaryStats> = wordRepository.statsState
    val clipboardCount: StateFlow<Int> = clipboardHistoryManager.clipsState
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _systemStatus = MutableStateFlow(ImeSystemStatus())
    val systemStatus: StateFlow<ImeSystemStatus> = _systemStatus.asStateFlow()

    private val _validationState = MutableStateFlow<ApiValidationState>(ApiValidationState.Idle)
    val validationState: StateFlow<ApiValidationState> = _validationState.asStateFlow()

    private val _gboardImportFeedback = MutableStateFlow<GboardImportFeedback>(GboardImportFeedback.Idle)
    val gboardImportFeedback: StateFlow<GboardImportFeedback> = _gboardImportFeedback.asStateFlow()

    init {
        refreshSystemStatus()
    }

    fun refreshSystemStatus() {
        val context = getApplication<Application>()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val targetComponent = ComponentName(context, ChalakInputMethodService::class.java)

        val enabled = imm?.enabledInputMethodList?.any { info ->
            info.component == targetComponent || info.packageName == context.packageName
        } ?: false

        val defaultImeId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val defaultComponent = defaultImeId?.let { ComponentName.unflattenFromString(it) }
        val selected = defaultComponent == targetComponent ||
            defaultComponent?.packageName == context.packageName

        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val accessibilityEnabled = if (BuildConfig.HAS_SCREEN_READER) {
            isAccessibilityServiceEnabled(context) || ScreenContextStore.serviceConnected.value
        } else {
            false
        }

        _systemStatus.value = ImeSystemStatus(
            isKeyboardEnabled = enabled,
            isKeyboardSelected = selected,
            hasMicPermission = micGranted,
            isScreenReaderEnabled = accessibilityEnabled
        )
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (!BuildConfig.HAS_SCREEN_READER) return false
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expectedComponent = ComponentName(
            context.packageName,
            "com.chalaktyper.ime.ScreenContextAccessibilityService"
        )
        return enabledServices
            .split(':')
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == expectedComponent }
    }

    fun saveAndValidateApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        viewModelScope.launch {
            if (trimmed.isEmpty()) {
                settingsRepository.saveApiKey("", validated = false)
                _validationState.value = ApiValidationState.Invalid("API key cleared.")
                return@launch
            }

            _validationState.value = ApiValidationState.Testing
            settingsRepository.saveApiKey(trimmed, validated = false)

            val current = settings.value
            when (
                val result = geminiService.validateApiKey(
                    apiKey = trimmed,
                    model = current.selectedModel,
                    thinkingLevel = current.thinkingLevel
                )
            ) {
                is GeminiResult.Success -> {
                    settingsRepository.setApiKeyValidated(true, result.latencyMs)
                    _validationState.value = ApiValidationState.Valid(
                        latencyMs = result.latencyMs,
                        modelId = result.modelUsed
                    )
                }
                is GeminiResult.Failure -> {
                    settingsRepository.setApiKeyValidated(false)
                    _validationState.value = ApiValidationState.Invalid(result.message)
                }
            }
        }
    }

    fun clearValidationFeedback() {
        _validationState.value = ApiValidationState.Idle
    }

    fun setSelectedModel(model: GeminiModelOption) {
        viewModelScope.launch { settingsRepository.setSelectedModel(model) }
    }

    fun setThinkingLevel(level: ThinkingLevelOption) {
        viewModelScope.launch { settingsRepository.setThinkingLevel(level) }
    }

    fun setTargetLanguage(language: String) {
        viewModelScope.launch { settingsRepository.setTargetLanguage(language) }
    }

    fun setAutoTranslateMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoTranslateMode(enabled) }
    }

    fun setPreserveToneOnTranslate(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPreserveToneOnTranslate(enabled) }
    }

    fun setScreenContextEnabled(enabled: Boolean) {
        if (!enabled) {
            ScreenContextStore.clear()
        }
        viewModelScope.launch { settingsRepository.setScreenContextEnabled(enabled) }
    }

    fun setWordSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWordSuggestionsEnabled(enabled) }
    }

    fun setSyncSystemUserDictionary(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSyncSystemUserDictionary(enabled)
            if (enabled) {
                wordRepository.refreshSystemDictionary(force = true)
            }
        }
    }

    fun setLearnTypingHistory(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLearnTypingHistory(enabled) }
    }

    fun setClipboardHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setClipboardHistoryEnabled(enabled) }
    }

    fun clearClipboardHistory() {
        viewModelScope.launch {
            clipboardHistoryManager.clearAll()
        }
    }

    fun refreshSystemDictionaryNow() {
        wordRepository.refreshSystemDictionary(force = true)
    }

    fun importGboardDictionary(uri: Uri) {
        viewModelScope.launch {
            _gboardImportFeedback.value = GboardImportFeedback.Importing
            val context = getApplication<Application>()
            val fileName = resolveDisplayName(context, uri)
            val result = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    wordRepository.importGboardDictionary(stream, fileName)
                }
            }
            if (result == null) {
                _gboardImportFeedback.value = GboardImportFeedback.Done(
                    message = "Could not open the selected file.",
                    isError = true
                )
            } else if (result.errorMessage != null) {
                _gboardImportFeedback.value = GboardImportFeedback.Done(
                    message = result.errorMessage,
                    isError = true
                )
            } else {
                val scPart = if (result.importedShortcuts > 0) {
                    " (${result.importedShortcuts} shortcuts)"
                } else {
                    ""
                }
                val namePart = fileName?.let { " from $it" } ?: ""
                _gboardImportFeedback.value = GboardImportFeedback.Done(
                    message = "Imported ${result.importedWords} words$scPart$namePart",
                    isError = false
                )
            }
        }
    }

    fun clearLearnedWordHistory() {
        viewModelScope.launch {
            wordRepository.clearLearnedHistory()
            _gboardImportFeedback.value = GboardImportFeedback.Done(
                message = "Cleared on-device typing history.",
                isError = false
            )
        }
    }

    fun clearGboardImportedDictionary() {
        viewModelScope.launch {
            wordRepository.clearGboardImport()
            _gboardImportFeedback.value = GboardImportFeedback.Done(
                message = "Cleared imported Gboard dictionary.",
                isError = false
            )
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    fun saveCustomTone(id: String?, name: String, emoji: String, instruction: String) {
        viewModelScope.launch {
            settingsRepository.addOrUpdateCustomTone(id = id, name = name, emoji = emoji, instruction = instruction)
        }
    }

    fun deleteCustomTone(id: String) {
        viewModelScope.launch { settingsRepository.deleteCustomTone(id) }
    }

    fun setShowNumbersRow(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowNumbersRow(enabled) }
    }

    fun setAutoCapitalize(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoCapitalize(enabled) }
    }

    fun setKeyPreviewPopup(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeyPreviewPopup(enabled) }
    }

    fun setKeyPressSound(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeyPressSound(enabled) }
    }

    fun setHapticStrength(strength: HapticStrength) {
        viewModelScope.launch { settingsRepository.setHapticStrength(strength) }
    }

    fun setKeyboardHeight(height: KeyboardHeightOption) {
        viewModelScope.launch { settingsRepository.setKeyboardHeight(height) }
    }

    fun setKeyboardDimensionsAndPosition(
        heightPercent: Int,
        widthPercent: Int,
        horizontalPositionPercent: Int,
        bottomOffsetDp: Int
    ) {
        viewModelScope.launch {
            settingsRepository.setKeyboardDimensionsAndPosition(
                heightPercent = heightPercent,
                widthPercent = widthPercent,
                horizontalPositionPercent = horizontalPositionPercent,
                bottomOffsetDp = bottomOffsetDp
            )
        }
    }

    fun resetKeyboardLayout() {
        viewModelScope.launch { settingsRepository.resetKeyboardLayout() }
    }

    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch { settingsRepository.setAppearanceMode(mode) }
    }

    fun setThemeAccent(accent: KeyboardThemeAccent) {
        viewModelScope.launch { settingsRepository.setThemeAccent(accent) }
    }
}
