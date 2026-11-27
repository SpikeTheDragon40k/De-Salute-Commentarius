package dev.spike.desalute.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.spike.desalute.R

object RomanusColors {
    val Marble = Color(0xFFF7F4EE)
    val MarbleVein = Color(0xFFE6E0D6)
    val Terracotta = Color(0xFFB5523B)
    val TerracottaLight = Color(0xFFF4D6CC)
    val Bronze = Color(0xFF8C6A2F)
    val BronzeLight = Color(0xFFEBDDBE)
    val Ink = Color(0xFF2B2622)
    val Stone = Color(0xFF6B6259)
}

internal val RomanusColorScheme = lightColorScheme(
    primary = RomanusColors.Terracotta,
    onPrimary = Color.White,
    primaryContainer = RomanusColors.TerracottaLight,
    onPrimaryContainer = Color(0xFF3E1206),
    secondary = RomanusColors.Bronze,
    onSecondary = Color.White,
    secondaryContainer = RomanusColors.BronzeLight,
    onSecondaryContainer = Color(0xFF2B1F05),
    tertiary = RomanusColors.Bronze,
    background = RomanusColors.Marble,
    onBackground = RomanusColors.Ink,
    surface = RomanusColors.Marble,
    onSurface = RomanusColors.Ink,
    surfaceVariant = RomanusColors.MarbleVein,
    onSurfaceVariant = RomanusColors.Stone,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF9F5),
    surfaceContainer = Color(0xFFF1ECE3),
    surfaceContainerHigh = Color(0xFFEBE5DA),
    surfaceContainerHighest = RomanusColors.MarbleVein,
    outline = Color(0xFFA39788),
    outlineVariant = RomanusColors.MarbleVein,
)

/** Cinzel (bundled, SIL OFL) for titles and headings only; body text and numbers stay plain. */
private val Cinzel = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.cinzel, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

private fun TextStyle.cinzel() = copy(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold)

internal fun romanusTypography(base: Typography = Typography()) = base.copy(
    displayLarge = base.displayLarge.cinzel(),
    displayMedium = base.displayMedium.cinzel(),
    displaySmall = base.displaySmall.cinzel(),
    headlineLarge = base.headlineLarge.cinzel(),
    headlineMedium = base.headlineMedium.cinzel(),
    headlineSmall = base.headlineSmall.cinzel(),
    titleLarge = base.titleLarge.cinzel(),
)
