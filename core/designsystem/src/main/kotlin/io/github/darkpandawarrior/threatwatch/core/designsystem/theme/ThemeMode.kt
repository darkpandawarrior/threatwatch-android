package io.github.darkpandawarrior.threatwatch.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

/** Which face the app wears. Dark is the default: it is the analyst look the app is designed around. */
enum class ThemeMode {
    System,
    Dark,
    Light,
    ;

    /** True when this mode paints the dark palette, given whether the system currently is dark. */
    fun isDark(systemDark: Boolean): Boolean =
        when (this) {
            System -> systemDark
            Dark -> true
            Light -> false
        }

    @Composable
    fun resolveDark(): Boolean = isDark(isSystemInDarkTheme())

    companion object {
        val Default: ThemeMode = Dark

        /** The stored name back to a mode; anything unknown or missing is [Default]. */
        fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: Default
    }
}
