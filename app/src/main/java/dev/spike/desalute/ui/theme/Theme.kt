package dev.spike.desalute.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = Teal40,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = Color(0xFF00201F),
)

private val DarkColors = darkColorScheme(
    primary = Teal80,
    onPrimary = Color(0xFF00363A),
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealContainerLight,
)

private val DraculaColors = darkColorScheme(
    primary = Dracula.Purple,
    onPrimary = Dracula.Background,
    primaryContainer = Dracula.CurrentLine,
    onPrimaryContainer = Dracula.Foreground,
    secondary = Dracula.Pink,
    onSecondary = Dracula.Background,
    secondaryContainer = Dracula.CurrentLine,
    onSecondaryContainer = Dracula.Pink,
    tertiary = Dracula.Cyan,
    onTertiary = Dracula.Background,
    background = Dracula.Background,
    onBackground = Dracula.Foreground,
    surface = Dracula.Background,
    onSurface = Dracula.Foreground,
    surfaceVariant = Dracula.CurrentLine,
    onSurfaceVariant = Dracula.Foreground,
    surfaceContainerLowest = Dracula.Background,
    surfaceContainerLow = Dracula.Background,
    surfaceContainer = Dracula.CurrentLine,
    surfaceContainerHigh = Dracula.CurrentLine,
    surfaceContainerHighest = Dracula.CurrentLine,
    outline = Dracula.Comment,
    outlineVariant = Dracula.CurrentLine,
    error = Dracula.Red,
    onError = Dracula.Background,
)

fun Palette.colorScheme(): ColorScheme = when (this) {
    Palette.LIGHT -> LightColors
    Palette.DARK -> DarkColors
    Palette.DRACULA -> DraculaColors
    Palette.ROMANUS -> RomanusColorScheme
}

/** The palette in use, for the few places that look different under Romanus. */
val LocalPalette = staticCompositionLocalOf { Palette.LIGHT }

@Composable
fun DeSaluteTheme(palette: Palette, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.colorScheme(),
            typography = if (palette == Palette.ROMANUS) romanusTypography() else Typography(),
            content = content,
        )
    }
}
