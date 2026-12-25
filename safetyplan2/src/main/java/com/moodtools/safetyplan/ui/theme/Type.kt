package com.moodtools.safetyplan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun style(size: Double, line: Double, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** The design's sizes. */
internal val AppType = Typography(
    displaySmall = style(42.0, 46.0, FontWeight.Bold), // The app's name in setup.
    headlineLarge = style(33.0, 38.0, FontWeight.SemiBold), // An article's title.
    headlineMedium = style(27.0, 32.0, FontWeight.Bold), // A setup step; the emergency number.
    headlineSmall = style(24.0, 30.0), // Questions in dialogs.
    titleLarge = style(22.0, 28.0, FontWeight.Medium), // A screen's name in its bar.
    titleMedium = style(18.0, 24.0, FontWeight.SemiBold), // A section's name.
    titleSmall = style(15.0, 20.0, FontWeight.SemiBold), // A small heading above a card.
    bodyLarge = style(16.0, 23.0),
    bodyMedium = style(14.0, 19.0),
    bodySmall = style(13.0, 18.0),
    labelLarge = style(16.0, 21.0, FontWeight.SemiBold), // Buttons.
    labelMedium = style(12.0, 16.0, FontWeight.Medium), // Tabs.
    labelSmall = style(12.0, 16.0, FontWeight.Medium),
)

/** The person's own words, in serif: what they wrote, a contact's name, and examples they can make their own. */
object OwnText {
    val line = style(18.5, 25.0).own()
    val name = style(16.0, 21.0).own()
    val example = style(17.0, 23.0).own()

    /** Roboto Serif's own digits hang below the line; phone numbers read better with these. */
    private fun TextStyle.own() = copy(fontFamily = OwnWords, fontFeatureSettings = "lnum")
}

/** Text large enough that rows stack: icons go above their text and buttons below it. */
@Composable
@ReadOnlyComposable
fun isLargeText(): Boolean = LocalDensity.current.fontScale >= 1.5f
