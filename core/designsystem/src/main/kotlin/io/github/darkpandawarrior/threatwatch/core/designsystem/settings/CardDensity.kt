package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether the user chose compact story cards. `false`, the comfortable card, unless the app says otherwise. */
val LocalCompactCards = staticCompositionLocalOf { false }
