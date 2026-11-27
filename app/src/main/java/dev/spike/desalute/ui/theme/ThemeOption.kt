package dev.spike.desalute.ui.theme

/** What the user picks in Settings. */
enum class ThemeOption {
    SYSTEM,
    LIGHT,
    DARK,
    DRACULA,
    ;

    /** The palette actually drawn, given whether the system is currently in dark mode. */
    fun resolve(systemInDarkTheme: Boolean): Palette = when (this) {
        SYSTEM -> if (systemInDarkTheme) Palette.DARK else Palette.LIGHT
        LIGHT -> Palette.LIGHT
        DARK -> Palette.DARK
        DRACULA -> Palette.DRACULA
    }
}

enum class Palette(val isDark: Boolean) {
    LIGHT(isDark = false),
    DARK(isDark = true),
    DRACULA(isDark = true),
}
