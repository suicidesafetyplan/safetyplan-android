package com.moodtools.safetyplan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// The "Blend" design's colours: one family of blues, neutrals, and red only for the emergency number (`error`).

private val Light = lightColorScheme(
    primary = Color(0xFF1C61AB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE8F6),
    onPrimaryContainer = Color(0xFF123F70),
    secondary = Color(0xFF1C61AB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBE8F6),
    onSecondaryContainer = Color(0xFF123F70),
    tertiary = Color(0xFF1C61AB),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDBE8F6),
    onTertiaryContainer = Color(0xFF123F70),
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF17232F),
    surface = Color(0xFFF4F5F7),
    onSurface = Color(0xFF17232F),
    surfaceVariant = Color(0xFFE8ECF1),
    onSurfaceVariant = Color(0xFF55616D),
    surfaceTint = Color(0xFF1C61AB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE8ECF1),
    surfaceContainerHigh = Color(0xFFE8ECF1),
    surfaceContainerHighest = Color(0xFFE0E5EB),
    outline = Color(0xFF7A8590),
    outlineVariant = Color(0xFFD8DCE1),
    error = Color(0xFFC3281E),
    onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FC4FC),
    onPrimary = Color(0xFF0B2644),
    primaryContainer = Color(0xFF1F3A56),
    onPrimaryContainer = Color(0xFFD6E8FB),
    secondary = Color(0xFF8FC4FC),
    onSecondary = Color(0xFF0B2644),
    secondaryContainer = Color(0xFF1F3A56),
    onSecondaryContainer = Color(0xFFD6E8FB),
    tertiary = Color(0xFF8FC4FC),
    onTertiary = Color(0xFF0B2644),
    tertiaryContainer = Color(0xFF1F3A56),
    onTertiaryContainer = Color(0xFFD6E8FB),
    background = Color(0xFF0F1215),
    onBackground = Color(0xFFF1F5F8),
    surface = Color(0xFF0F1215),
    onSurface = Color(0xFFF1F5F8),
    surfaceVariant = Color(0xFF191E24),
    onSurfaceVariant = Color(0xFFABB5BF),
    surfaceTint = Color(0xFF8FC4FC),
    surfaceContainerLowest = Color(0xFF1C2126),
    surfaceContainerLow = Color(0xFF1C2126),
    surfaceContainer = Color(0xFF191E24),
    surfaceContainerHigh = Color(0xFF252B32),
    surfaceContainerHighest = Color(0xFF2D343C),
    outline = Color(0xFF87919B),
    outlineVariant = Color(0xFF343A41),
    error = Color(0xFFC9342A),
    onError = Color.White,
)

/** The design's colours that Material has no place for. */
@Immutable
data class FillColors(
    /** Behind filled buttons and the helpline card. In the dark it is deeper than `primary`, which is for text and icons. */
    val fill: Color,
    val onFill: Color,
)

private val LightFill = FillColors(Color(0xFF1C61AB), Color.White)
private val DarkFill = FillColors(Color(0xFF2468B5), Color.White)

val LocalFillColors = staticCompositionLocalOf { LightFill }

/**
 * No dynamic colour. Cards are `surfaceContainerLowest` on `background`, the tab bar is `surfaceContainer`,
 * tonal buttons and chips are `secondaryContainer`, links and plain icons are `primary`, filled buttons are
 * [LocalFillColors], and `error` is only for the emergency number.
 */
@Composable
fun SafetyPlanTheme(isDark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFillColors provides if (isDark) DarkFill else LightFill) {
        MaterialTheme(colorScheme = if (isDark) Dark else Light, typography = AppType, content = content)
    }
}
