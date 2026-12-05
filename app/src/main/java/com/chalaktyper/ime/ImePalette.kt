package com.chalaktyper.ime

import android.content.Context
import android.content.res.Configuration
import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.AppearanceMode
import com.chalaktyper.data.KeyboardThemeAccent

data class ImePalette(
    val isDark: Boolean,
    val deckBackground: Int,
    val cardBackground: Int,
    val surfaceLowest: Int,
    val surfaceLow: Int,
    val surfaceContainer: Int,
    val surfaceHigh: Int,
    val surfaceHighest: Int,
    val keyAlphaFill: Int,
    val keyNumberFill: Int,
    val keyFuncFill: Int,
    val keyPressedFill: Int,
    val keyBorder: Int,
    val keyTopSheen: Int,
    val keyShadow: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outline: Int,
    val outlineVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val secondary: Int,
    val onSecondary: Int,
    val tertiary: Int,
    val success: Int,
    val warning: Int,
    val error: Int
) {
    companion object {
        fun resolve(context: Context, settings: AppSettings): ImePalette {
            val isDark = when (settings.appearanceMode) {
                AppearanceMode.DARK -> true
                AppearanceMode.LIGHT -> false
                AppearanceMode.SYSTEM -> {
                    val nightFlags = context.resources.configuration.uiMode and
                        Configuration.UI_MODE_NIGHT_MASK
                    nightFlags == Configuration.UI_MODE_NIGHT_YES
                }
            }

            return if (isDark) darkPalette(settings.themeAccent) else lightPalette(settings.themeAccent)
        }

        private fun darkPalette(accent: KeyboardThemeAccent): ImePalette {
            val primaryColor = accent.primaryHex
            val onPrimaryColor = if (accent == KeyboardThemeAccent.KEYFLOW_BLUE) {
                0xFF061D40.toInt()
            } else {
                0xFF0A1018.toInt()
            }
            return ImePalette(
                isDark = true,
                deckBackground = 0xFF191C22.toInt(),
                cardBackground = 0xFF1F232A.toInt(),
                surfaceLowest = 0xFF0C0E12.toInt(),
                surfaceLow = 0xFF191C22.toInt(),
                surfaceContainer = 0xFF1F232A.toInt(),
                surfaceHigh = 0xFF282D36.toInt(),
                surfaceHighest = 0xFF323742.toInt(),
                keyAlphaFill = 0xFF282D36.toInt(),
                keyNumberFill = 0xFF191C22.toInt(),
                keyFuncFill = 0xFF1F232A.toInt(),
                keyPressedFill = 0xFF323742.toInt(),
                keyBorder = 0xFF353B45.toInt(),
                keyTopSheen = 0x1AFFFFFF,
                keyShadow = 0x73000000,
                onSurface = 0xFFECEFF4.toInt(),
                onSurfaceVariant = 0xFFB4BCC8.toInt(),
                outline = 0xFF828B99.toInt(),
                outlineVariant = 0xFF353B45.toInt(),
                primary = primaryColor,
                onPrimary = onPrimaryColor,
                secondary = 0xFFA4B2C4.toInt(),
                onSecondary = 0xFF131C26.toInt(),
                tertiary = 0xFFDF9B99.toInt(),
                success = 0xFF6FC298.toInt(),
                warning = 0xFFDFB66A.toInt(),
                error = 0xFFEEA4A0.toInt()
            )
        }

        private fun lightPalette(accent: KeyboardThemeAccent): ImePalette {
            val primaryColor = when (accent) {
                KeyboardThemeAccent.KEYFLOW_BLUE -> 0xFF0066CC.toInt()
                KeyboardThemeAccent.CYBER_TEAL -> 0xFF0D9488.toInt()
                KeyboardThemeAccent.MIDNIGHT_VIOLET -> 0xFF6D28D9.toInt()
                KeyboardThemeAccent.AMBER_CARBON -> 0xFFB45309.toInt()
            }
            return ImePalette(
                isDark = false,
                deckBackground = 0xFFF8F9FB.toInt(),
                cardBackground = 0xFFECEFF4.toInt(),
                surfaceLowest = 0xFFFFFFFF.toInt(),
                surfaceLow = 0xFFF8F9FB.toInt(),
                surfaceContainer = 0xFFECEFF4.toInt(),
                surfaceHigh = 0xFFE2E6EE.toInt(),
                surfaceHighest = 0xFFD5DBE5.toInt(),
                keyAlphaFill = 0xFFE2E6EE.toInt(),
                keyNumberFill = 0xFFF8F9FB.toInt(),
                keyFuncFill = 0xFFECEFF4.toInt(),
                keyPressedFill = 0xFFD5DBE5.toInt(),
                keyBorder = 0xFFD1D6E0.toInt(),
                keyTopSheen = 0xD9FFFFFF.toInt(),
                keyShadow = 0x240F172A,
                onSurface = 0xFF111827.toInt(),
                onSurfaceVariant = 0xFF4B5565.toInt(),
                outline = 0xFF5F6775.toInt(),
                outlineVariant = 0xFFD1D6E0.toInt(),
                primary = primaryColor,
                onPrimary = 0xFFFFFFFF.toInt(),
                secondary = 0xFF475569.toInt(),
                onSecondary = 0xFFFFFFFF.toInt(),
                tertiary = 0xFFB45353.toInt(),
                success = 0xFF15803D.toInt(),
                warning = 0xFFB45309.toInt(),
                error = 0xFFB91C1C.toInt()
            )
        }
    }
}
