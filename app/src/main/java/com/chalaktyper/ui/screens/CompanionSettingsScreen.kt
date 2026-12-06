package com.chalaktyper.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.chalaktyper.BuildConfig
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.AppearanceMode
import com.chalaktyper.data.GeminiModelOption
import com.chalaktyper.data.HapticStrength
import com.chalaktyper.data.KeyboardHeightOption
import com.chalaktyper.data.KeyboardThemeAccent
import com.chalaktyper.data.TargetLanguageOption
import com.chalaktyper.data.ThinkingLevelOption
import com.chalaktyper.dictionary.DictionaryStats
import com.chalaktyper.ime.SupportedChatApps
import com.chalaktyper.ui.ApiValidationState
import com.chalaktyper.ui.GboardImportFeedback
import com.chalaktyper.ui.ImeSystemStatus
import com.chalaktyper.ui.components.GlassCard
import com.chalaktyper.ui.theme.LocalExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanionSettingsScreen(
    settings: AppSettings,
    systemStatus: ImeSystemStatus,
    validationState: ApiValidationState,
    dictionaryStats: DictionaryStats,
    gboardImportFeedback: GboardImportFeedback,
    clipboardCount: Int,
    onSaveAndValidateKey: (String) -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit,
    onSelectThinkingLevel: (ThinkingLevelOption) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onTogglePreserveTone: (Boolean) -> Unit,
    onToggleAutoTranslate: (Boolean) -> Unit,
    onToggleScreenContext: (Boolean) -> Unit,
    onToggleWordSuggestions: (Boolean) -> Unit,
    onToggleSyncSystemDictionary: (Boolean) -> Unit,
    onToggleLearnTypingHistory: (Boolean) -> Unit,
    onImportGboardFile: (Uri) -> Unit,
    onRefreshSystemDictionary: () -> Unit,
    onClearLearnedHistory: () -> Unit,
    onClearGboardImport: () -> Unit,
    onToggleClipboardHistory: (Boolean) -> Unit,
    onClearClipboardHistory: () -> Unit,
    onSelectHapticStrength: (HapticStrength) -> Unit,
    onToggleKeyPressSound: (Boolean) -> Unit,
    onToggleKeyPreview: (Boolean) -> Unit,
    onToggleNumbersRow: (Boolean) -> Unit,
    onToggleAutoCapitalize: (Boolean) -> Unit,
    onSelectKeyboardHeight: (KeyboardHeightOption) -> Unit,
    onUpdateKeyboardLayout: (heightPercent: Int, widthPercent: Int, horizontalPositionPercent: Int, bottomOffsetDp: Int) -> Unit,
    onResetKeyboardLayout: () -> Unit,
    onSelectAppearanceMode: (AppearanceMode) -> Unit,
    onSelectThemeAccent: (KeyboardThemeAccent) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    var apiKeyInput by remember { mutableStateOf(settings.geminiApiKey) }
    var showKeyPlaintext by remember { mutableStateOf(false) }
    var languageMenuExpanded by remember { mutableStateOf(false) }

    var draftHeightPct by remember { mutableFloatStateOf(settings.keyboardHeightPercent.toFloat()) }
    var draftWidthPct by remember { mutableFloatStateOf(settings.keyboardWidthPercent.toFloat()) }
    var draftHorizPosPct by remember { mutableFloatStateOf(settings.keyboardHorizontalPositionPercent.toFloat()) }
    var draftBottomOffsetDp by remember { mutableFloatStateOf(settings.keyboardBottomOffsetDp.toFloat()) }

    LaunchedEffect(
        settings.keyboardHeightPercent,
        settings.keyboardWidthPercent,
        settings.keyboardHorizontalPositionPercent,
        settings.keyboardBottomOffsetDp
    ) {
        draftHeightPct = settings.keyboardHeightPercent.toFloat()
        draftWidthPct = settings.keyboardWidthPercent.toFloat()
        draftHorizPosPct = settings.keyboardHorizontalPositionPercent.toFloat()
        draftBottomOffsetDp = settings.keyboardBottomOffsetDp.toFloat()
    }
    val gboardFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportGboardFile(uri)
        }
    }

    LaunchedEffect(settings.geminiApiKey) {
        if (apiKeyInput.isEmpty() && settings.geminiApiKey.isNotEmpty()) {
            apiKeyInput = settings.geminiApiKey
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Gemini API Key Card
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Gemini API Key",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Model: ${settings.selectedModel.modelId}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = if (settings.apiKeyValidated) MaterialTheme.colorScheme.primary else ext.outlineMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "API Key (DataStore Preferences)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("AQ... or AIzaSy...", color = ext.outlineMuted) },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = ext.outlineMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showKeyPlaintext = !showKeyPlaintext }) {
                            Icon(
                                imageVector = if (showKeyPlaintext) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility"
                            )
                        }
                    },
                    visualTransformation = if (showKeyPlaintext) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ext.surfaceLowest.copy(alpha = 0.85f),
                        unfocusedContainerColor = ext.surfaceLowest.copy(alpha = 0.80f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusText = when (validationState) {
                        is ApiValidationState.Testing -> "Checking connection..."
                        is ApiValidationState.Valid -> "Key verified • ${validationState.latencyMs}ms latency"
                        is ApiValidationState.Invalid -> validationState.message
                        ApiValidationState.Idle -> when {
                            settings.apiKeyValidated && settings.lastValidationLatencyMs > 0 ->
                                "Key verified • ${settings.lastValidationLatencyMs}ms latency"
                            settings.apiKeyValidated -> "Key verified ✓"
                            settings.hasApiKey -> "Saved • tap Validate Key"
                            else -> "Enter Google AI Studio key"
                        }
                    }
                    val statusColor = when (validationState) {
                        is ApiValidationState.Invalid -> MaterialTheme.colorScheme.error
                        is ApiValidationState.Valid -> MaterialTheme.colorScheme.primary
                        else -> if (settings.apiKeyValidated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    Button(
                        onClick = { onSaveAndValidateKey(apiKeyInput) },
                        enabled = validationState !is ApiValidationState.Testing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (validationState is ApiValidationState.Testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Validate Key", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Gemini Model (Interactions API)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GeminiModelOption.entries.forEach { model ->
                        FilterChip(
                            selected = settings.selectedModel == model,
                            onClick = { onSelectModel(model) },
                            label = { Text(model.displayName, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Thinking Depth",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThinkingLevelOption.entries.forEach { level ->
                        val enabled = level != ThinkingLevelOption.MINIMAL || settings.selectedModel.supportsMinimalThinking
                        FilterChip(
                            selected = settings.thinkingLevel == level,
                            onClick = { if (enabled) onSelectThinkingLevel(level) },
                            enabled = enabled,
                            label = { Text(level.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // 2. Smart Reply Screen Reader Section (optional screenReader build only)
        if (BuildConfig.HAS_SCREEN_READER) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Smart Reply Screen Reader",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    GlassCard {
                        CheckboxSettingRow(
                            title = "Read Chat Screens Automatically",
                            subtitle = "Read visible incoming messages in chat apps when tapping Reply (fallback: Clipboard)",
                            checked = settings.screenContextEnabled,
                            onCheckedChange = onToggleScreenContext
                        )

                        SettingsDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = null,
                                    tint = if (systemStatus.isScreenReaderEnabled) ext.success else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (systemStatus.isScreenReaderEnabled) {
                                            "Accessibility Reader Active"
                                        } else {
                                            "Accessibility Permission Needed"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Ephemeral in-memory only · never saved",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = if (systemStatus.isScreenReaderEnabled) "Manage" else "Enable",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SupportedChatApps.displayNamesSummary.forEach { appName ->
                                Surface(
                                    color = ext.surfaceHigh.copy(alpha = 0.85f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = appName,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2b. Word Suggestions & Gboard Dictionary Sync
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Word Suggestions & Dictionary Sync",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                GlassCard {
                    CheckboxSettingRow(
                        title = "Predictive Word Strip",
                        subtitle = "Show live word & next-word pills above keys",
                        checked = settings.wordSuggestionsEnabled,
                        onCheckedChange = onToggleWordSuggestions
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Sync Android User Dictionary",
                        subtitle = when {
                            !settings.syncSystemUserDictionary -> "Disabled"
                            !dictionaryStats.systemDictionaryAccessible ->
                                "Syncs automatically once Chalak Typer is your active keyboard"
                            else -> "Synced ${dictionaryStats.systemSyncedCount} system personal words"
                        },
                        checked = settings.syncSystemUserDictionary,
                        onCheckedChange = onToggleSyncSystemDictionary
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Learn On-Device Word History",
                        subtitle = "${dictionaryStats.learnedWordCount} words · ${dictionaryStats.learnedPairCount} next-word pairs learned (ignores passwords & OTPs)",
                        checked = settings.learnTypingHistory,
                        onCheckedChange = onToggleLearnTypingHistory
                    )

                    SettingsDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Import Gboard Dictionary",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (dictionaryStats.gboardImportedCount > 0) {
                                        "${dictionaryStats.gboardImportedCount} imported words · ${dictionaryStats.gboardShortcutCount} shortcuts"
                                    } else {
                                        "Gboard → Settings → Dictionary → Personal dictionary → Export (.zip)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = {
                                gboardFileLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "text/plain",
                                        "text/tab-separated-values",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = gboardImportFeedback !is GboardImportFeedback.Importing,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (gboardImportFeedback is GboardImportFeedback.Importing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "Import", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (gboardImportFeedback is GboardImportFeedback.Done) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = gboardImportFeedback.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (gboardImportFeedback.isError) MaterialTheme.colorScheme.error else ext.success
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefreshSystemDictionary,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(text = "Sync System Dict", fontSize = 11.5.sp)
                        }
                        if (dictionaryStats.learnedWordCount > 0) {
                            OutlinedButton(
                                onClick = onClearLearnedHistory,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(text = "Clear History", fontSize = 11.5.sp)
                            }
                        }
                        if (dictionaryStats.gboardImportedCount > 0) {
                            OutlinedButton(
                                onClick = onClearGboardImport,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(text = "Clear Gboard Import", fontSize = 11.5.sp)
                            }
                        }
                    }

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Clipboard History Manager",
                        subtitle = "$clipboardCount saved clips · tap clipboard icon on toolbar to paste or pin",
                        checked = settings.clipboardHistoryEnabled,
                        onCheckedChange = onToggleClipboardHistory
                    )
                    if (clipboardCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onClearClipboardHistory,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(text = "Clear Clipboard History", fontSize = 11.5.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Android blocks external apps from reading Gboard's private auto-learned cache, so Chalak Typer combines Android's User Dictionary, Gboard .zip exports, and your private on-device typing history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Translation Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Translation",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Target Language",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Used by toolbar Translate toggle",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            Surface(
                                onClick = { languageMenuExpanded = true },
                                color = ext.surfaceHigh.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = settings.targetLanguage,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Choose language",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = languageMenuExpanded,
                                onDismissRequest = { languageMenuExpanded = false }
                            ) {
                                TargetLanguageOption.supportedLanguages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text("${lang.flag} ${lang.name} (${lang.nativeLabel})") },
                                        onClick = {
                                            onSelectTargetLanguage(lang.name)
                                            languageMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Preserve Original Tone",
                        subtitle = "Keep casual or formal register",
                        checked = settings.preserveToneOnTranslate,
                        onCheckedChange = onTogglePreserveTone
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Auto-Translate on Send",
                        subtitle = "Automatically translate draft when pressing Send",
                        checked = settings.autoTranslateMode,
                        onCheckedChange = onToggleAutoTranslate
                    )
                }
            }
        }

        // 3. Keyboard & Haptics Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Keyboard & Haptics",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                GlassCard {
                    CheckboxSettingRow(
                        title = "Haptic Feedback",
                        subtitle = if (settings.hapticStrength == HapticStrength.OFF) {
                            "Disabled"
                        } else {
                            "Vibrate on keycap press (${settings.hapticStrength.durationMs}ms)"
                        },
                        checked = settings.hapticStrength != HapticStrength.OFF,
                        onCheckedChange = { enabled ->
                            onSelectHapticStrength(if (enabled) HapticStrength.MEDIUM else HapticStrength.OFF)
                        }
                    )

                    if (settings.hapticStrength != HapticStrength.OFF) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(HapticStrength.LIGHT, HapticStrength.MEDIUM, HapticStrength.STRONG).forEach { level ->
                                FilterChip(
                                    selected = settings.hapticStrength == level,
                                    onClick = { onSelectHapticStrength(level) },
                                    label = { Text(level.label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Keypress Sound",
                        subtitle = "Subtle mechanical click audio",
                        checked = settings.keyPressSound,
                        onCheckedChange = onToggleKeyPressSound
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Key Preview Popup",
                        subtitle = "Show enlarged character on tap",
                        checked = settings.keyPreviewPopup,
                        onCheckedChange = onToggleKeyPreview
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Dedicated Number Row",
                        subtitle = "Pin 1–0 above QWERTY keys",
                        checked = settings.showNumbersRow,
                        onCheckedChange = onToggleNumbersRow
                    )

                    SettingsDivider()

                    CheckboxSettingRow(
                        title = "Auto-Capitalize Sentences",
                        subtitle = "Capitalize first letter after punctuation",
                        checked = settings.autoCapitalize,
                        onCheckedChange = onToggleAutoCapitalize
                    )

                    SettingsDivider()

                    Text(
                        text = "Appearance & Accent",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppearanceMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.appearanceMode == mode,
                                onClick = { onSelectAppearanceMode(mode) },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardThemeAccent.entries.forEach { accent ->
                            FilterChip(
                                selected = settings.themeAccent == accent,
                                onClick = { onSelectThemeAccent(accent) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(accent.primaryHex))
                                    )
                                },
                                label = { Text(accent.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Keyboard Size & Position Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Keyboard Size & Position",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                GlassCard {
                    KeyboardLayoutPreview(
                        heightPercent = draftHeightPct.roundToInt(),
                        widthPercent = draftWidthPct.roundToInt(),
                        horizontalPositionPercent = draftHorizPosPct.roundToInt(),
                        bottomOffsetDp = draftBottomOffsetDp.roundToInt()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Height Presets & Position",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardHeightOption.entries.forEach { height ->
                            FilterChip(
                                selected = draftHeightPct.roundToInt() in (height.heightPercent - 4)..(height.heightPercent + 4),
                                onClick = {
                                    draftHeightPct = height.heightPercent.toFloat()
                                    onSelectKeyboardHeight(height)
                                },
                                label = { Text("${height.label} (${height.heightPercent}%)", fontSize = 12.sp) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val curW = draftWidthPct.roundToInt()
                        val curX = draftHorizPosPct.roundToInt()
                        FilterChip(
                            selected = curW in 78..86 && curX <= 10,
                            onClick = {
                                draftWidthPct = 82f
                                draftHorizPosPct = 0f
                                onUpdateKeyboardLayout(
                                    draftHeightPct.roundToInt(),
                                    82,
                                    0,
                                    draftBottomOffsetDp.roundToInt()
                                )
                            },
                            label = { Text("◀ Left 82%", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = curW == AppSettings.MAX_WIDTH_PERCENT,
                            onClick = {
                                draftWidthPct = 100f
                                draftHorizPosPct = 50f
                                onUpdateKeyboardLayout(
                                    draftHeightPct.roundToInt(),
                                    100,
                                    50,
                                    draftBottomOffsetDp.roundToInt()
                                )
                            },
                            label = { Text("Full Width", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = curW in 78..86 && curX >= 90,
                            onClick = {
                                draftWidthPct = 82f
                                draftHorizPosPct = 100f
                                onUpdateKeyboardLayout(
                                    draftHeightPct.roundToInt(),
                                    82,
                                    100,
                                    draftBottomOffsetDp.roundToInt()
                                )
                            },
                            label = { Text("Right 82% ▶", fontSize = 12.sp) }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledLayoutSlider(
                        label = "Keyboard Height",
                        valueText = "${draftHeightPct.roundToInt()}%",
                        value = draftHeightPct,
                        valueRange = AppSettings.MIN_HEIGHT_PERCENT.toFloat()..AppSettings.MAX_HEIGHT_PERCENT.toFloat(),
                        onValueChange = { draftHeightPct = it },
                        onValueChangeFinished = {
                            onUpdateKeyboardLayout(
                                draftHeightPct.roundToInt(),
                                draftWidthPct.roundToInt(),
                                draftHorizPosPct.roundToInt(),
                                draftBottomOffsetDp.roundToInt()
                            )
                        }
                    )

                    LabeledLayoutSlider(
                        label = "Keyboard Width",
                        valueText = "${draftWidthPct.roundToInt()}%",
                        value = draftWidthPct,
                        valueRange = AppSettings.MIN_WIDTH_PERCENT.toFloat()..AppSettings.MAX_WIDTH_PERCENT.toFloat(),
                        onValueChange = { draftWidthPct = it },
                        onValueChangeFinished = {
                            onUpdateKeyboardLayout(
                                draftHeightPct.roundToInt(),
                                draftWidthPct.roundToInt(),
                                draftHorizPosPct.roundToInt(),
                                draftBottomOffsetDp.roundToInt()
                            )
                        }
                    )

                    val isNarrow = draftWidthPct.roundToInt() < AppSettings.MAX_WIDTH_PERCENT
                    LabeledLayoutSlider(
                        label = if (isNarrow) "Horizontal Position" else "Horizontal Position (narrow width first)",
                        valueText = when {
                            !isNarrow -> "Centered"
                            draftHorizPosPct.roundToInt() <= 10 -> "Left"
                            draftHorizPosPct.roundToInt() >= 90 -> "Right"
                            else -> "${draftHorizPosPct.roundToInt()}%"
                        },
                        value = draftHorizPosPct,
                        valueRange = 0f..100f,
                        enabled = isNarrow,
                        onValueChange = { draftHorizPosPct = it },
                        onValueChangeFinished = {
                            onUpdateKeyboardLayout(
                                draftHeightPct.roundToInt(),
                                draftWidthPct.roundToInt(),
                                draftHorizPosPct.roundToInt(),
                                draftBottomOffsetDp.roundToInt()
                            )
                        }
                    )

                    LabeledLayoutSlider(
                        label = "Vertical Position (Bottom Lift)",
                        valueText = "${draftBottomOffsetDp.roundToInt()} dp",
                        value = draftBottomOffsetDp,
                        valueRange = 0f..AppSettings.MAX_BOTTOM_OFFSET_DP.toFloat(),
                        onValueChange = { draftBottomOffsetDp = it },
                        onValueChangeFinished = {
                            onUpdateKeyboardLayout(
                                draftHeightPct.roundToInt(),
                                draftWidthPct.roundToInt(),
                                draftHorizPosPct.roundToInt(),
                                draftBottomOffsetDp.roundToInt()
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tip: Tap the resize button on the keyboard toolbar to drag edges directly while typing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                draftHeightPct = AppSettings.DEFAULT_HEIGHT_PERCENT.toFloat()
                                draftWidthPct = AppSettings.DEFAULT_WIDTH_PERCENT.toFloat()
                                draftHorizPosPct = AppSettings.DEFAULT_HORIZONTAL_POS_PERCENT.toFloat()
                                draftBottomOffsetDp = AppSettings.DEFAULT_BOTTOM_OFFSET_DP.toFloat()
                                onResetKeyboardLayout()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(text = "Reset", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardLayoutPreview(
    heightPercent: Int,
    widthPercent: Int,
    horizontalPositionPercent: Int,
    bottomOffsetDp: Int
) {
    val ext = LocalExtendedColors.current
    val horizBias = ((horizontalPositionPercent - 50f) / 50f).coerceIn(-1f, 1f)
    val previewDeckHeight = (46f * (heightPercent / 100f)).coerceIn(32f, 64f).dp
    val previewBottomLift = (bottomOffsetDp * 0.34f).coerceIn(0f, 34f).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ext.surfaceLowest.copy(alpha = 0.92f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = "W $widthPercent% · H $heightPercent% · ↑ ${bottomOffsetDp}dp",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.TopStart)
        )

        Box(
            modifier = Modifier
                .align(BiasAlignment(horizBias, 1f))
                .padding(bottom = previewBottomLift)
                .fillMaxWidth(fraction = (widthPercent / 100f).coerceIn(0.65f, 1f))
                .height(previewDeckHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(ext.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                )
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ext.surfaceHighest.copy(alpha = 0.8f))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.22f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(ext.surfaceHigh)
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(ext.surfaceHighest)
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.22f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledLayoutSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun SettingsDivider() {
    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun CheckboxSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
