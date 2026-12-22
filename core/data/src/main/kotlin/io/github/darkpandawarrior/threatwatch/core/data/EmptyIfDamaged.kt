package io.github.darkpandawarrior.threatwatch.core.data

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences

/** A damaged file is replaced by an empty one. Without this every launch throws until the app's data is cleared. */
internal val emptyIfDamaged = ReplaceFileCorruptionHandler { emptyPreferences() }
