package com.chalaktyper.ui

import android.Manifest
import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chalaktyper.ui.components.AppNavTab
import com.chalaktyper.ui.components.CompanionHeader
import com.chalaktyper.ui.components.FloatingGlassBottomNav
import com.chalaktyper.ui.screens.CompanionSettingsScreen
import com.chalaktyper.ui.screens.OnboardingScreen
import com.chalaktyper.ui.screens.TonePromptsScreen
import com.chalaktyper.ui.theme.ChalakTyperTheme
import com.chalaktyper.ui.theme.LocalExtendedColors

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ChalakTyperTheme(appearanceMode = settings.appearanceMode) {
                ChalakCompanionApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ChalakCompanionApp(viewModel: MainViewModel) {
    var currentTab by rememberSaveable { mutableStateOf(AppNavTab.SETUP) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val systemStatus by viewModel.systemStatus.collectAsStateWithLifecycle()
    val validationState by viewModel.validationState.collectAsStateWithLifecycle()
    val dictionaryStats by viewModel.dictionaryStats.collectAsStateWithLifecycle()
    val gboardImportFeedback by viewModel.gboardImportFeedback.collectAsStateWithLifecycle()
    val clipboardCount by viewModel.clipboardCount.collectAsStateWithLifecycle()
    val ext = LocalExtendedColors.current

    // Sync system bars with current Light / Dark theme
    val view = LocalView.current
    if (!view.isInEditMode) {
        val bgArgb = ext.surfaceLow.toArgb()
        val navArgb = ext.surfaceLowest.toArgb()
        val isDark = ext.isDark
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = bgArgb
            @Suppress("DEPRECATION")
            window.navigationBarColor = navArgb
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    val setupStepCount = listOf(
        systemStatus.isKeyboardEnabled,
        systemStatus.isKeyboardSelected,
        settings.hasApiKey
    ).count { it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        ext.surfaceLow,
                        ext.surfaceLowest
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            when (currentTab) {
                AppNavTab.SETUP -> CompanionHeader(
                    subtitle = "Android IME Setup",
                    statusBadgeText = if (setupStepCount == 3) "Ready ✓" else "Step ${(setupStepCount + 1).coerceAtMost(3)} of 3",
                    statusBadgeColor = if (setupStepCount == 3) ext.success else MaterialTheme.colorScheme.primary
                )
                AppNavTab.SETTINGS -> CompanionHeader(
                    subtitle = "Preferences & Gemini API",
                    statusBadgeText = if (settings.apiKeyValidated) "Connected" else if (settings.hasApiKey) "Saved" else "No Key",
                    statusBadgeColor = if (settings.apiKeyValidated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                AppNavTab.TONES -> CompanionHeader(
                    subtitle = "Tones & Custom Prompts",
                    statusBadgeText = "${settings.allTones.size} active",
                    statusBadgeIsMonospace = true,
                    statusBadgeColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (currentTab) {
                    AppNavTab.SETUP -> OnboardingScreen(
                        settings = settings,
                        systemStatus = systemStatus,
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onNavigateToSettings = { currentTab = AppNavTab.SETTINGS }
                    )
                    AppNavTab.SETTINGS -> CompanionSettingsScreen(
                        settings = settings,
                        systemStatus = systemStatus,
                        validationState = validationState,
                        dictionaryStats = dictionaryStats,
                        gboardImportFeedback = gboardImportFeedback,
                        clipboardCount = clipboardCount,
                        onSaveAndValidateKey = viewModel::saveAndValidateApiKey,
                        onSelectModel = viewModel::setSelectedModel,
                        onSelectThinkingLevel = viewModel::setThinkingLevel,
                        onSelectTargetLanguage = viewModel::setTargetLanguage,
                        onTogglePreserveTone = viewModel::setPreserveToneOnTranslate,
                        onToggleAutoTranslate = viewModel::setAutoTranslateMode,
                        onToggleScreenContext = viewModel::setScreenContextEnabled,
                        onToggleWordSuggestions = viewModel::setWordSuggestionsEnabled,
                        onToggleSyncSystemDictionary = viewModel::setSyncSystemUserDictionary,
                        onToggleLearnTypingHistory = viewModel::setLearnTypingHistory,
                        onImportGboardFile = viewModel::importGboardDictionary,
                        onRefreshSystemDictionary = viewModel::refreshSystemDictionaryNow,
                        onClearLearnedHistory = viewModel::clearLearnedWordHistory,
                        onClearGboardImport = viewModel::clearGboardImportedDictionary,
                        onToggleClipboardHistory = viewModel::setClipboardHistoryEnabled,
                        onClearClipboardHistory = viewModel::clearClipboardHistory,
                        onSelectHapticStrength = viewModel::setHapticStrength,
                        onToggleKeyPressSound = viewModel::setKeyPressSound,
                        onToggleKeyPreview = viewModel::setKeyPreviewPopup,
                        onToggleNumbersRow = viewModel::setShowNumbersRow,
                        onToggleAutoCapitalize = viewModel::setAutoCapitalize,
                        onSelectKeyboardHeight = viewModel::setKeyboardHeight,
                        onUpdateKeyboardLayout = viewModel::setKeyboardDimensionsAndPosition,
                        onResetKeyboardLayout = viewModel::resetKeyboardLayout,
                        onSelectAppearanceMode = viewModel::setAppearanceMode,
                        onSelectThemeAccent = viewModel::setThemeAccent
                    )
                    AppNavTab.TONES -> TonePromptsScreen(
                        settings = settings,
                        onSaveCustomTone = viewModel::saveCustomTone,
                        onDeleteCustomTone = viewModel::deleteCustomTone
                    )
                }
            }
        }

        FloatingGlassBottomNav(
            selectedTab = currentTab,
            onSelectTab = { currentTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
