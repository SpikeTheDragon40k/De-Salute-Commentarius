package dev.spike.desalute.ui.theme

/** What the user picks in Settings. ROMANUS is offered only once unlocked. */
enum class ThemeOption {
    SYSTEM,
    LIGHT,
    DARK,
    DRACULA,
    ROMANUS,
    ;

    /** The palette actually drawn, given whether the system is currently in dark mode. */
    fun resolve(systemInDarkTheme: Boolean): Palette = when (this) {
        SYSTEM -> if (systemInDarkTheme) Palette.DARK else Palette.LIGHT
        LIGHT -> Palette.LIGHT
        DARK -> Palette.DARK
        DRACULA -> Palette.DRACULA
        ROMANUS -> Palette.ROMANUS
    }

    companion object {
        fun available(romanusUnlocked: Boolean) = entries.filter { it != ROMANUS || romanusUnlocked }
    }
}

enum class Palette(val isDark: Boolean) {
    LIGHT(isDark = false),
    DARK(isDark = true),
    DRACULA(isDark = true),
    ROMANUS(isDark = false),
}
