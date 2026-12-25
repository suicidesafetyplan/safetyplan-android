package com.moodtools.safetyplan.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.moodtools.safetyplan.R

/**
 * For the person's own words and the Guide's headings; everything else uses the system typeface. Roboto Serif
 * (SIL Open Font License, assets/licenses/) covers Latin, Vietnamese and Cyrillic. Android draws any other
 * script in the same text with the system's own fonts.
 */
val OwnWords: FontFamily = FontFamily(robotoSerif(FontWeight.Normal), robotoSerif(FontWeight.Medium), robotoSerif(FontWeight.SemiBold), robotoSerif(FontWeight.Bold))

@OptIn(ExperimentalTextApi::class)
private fun robotoSerif(weight: FontWeight) =
    Font(R.font.roboto_serif, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
