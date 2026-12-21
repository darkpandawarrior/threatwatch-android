package io.github.darkpandawarrior.threatwatch

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

/** A session refresh shorter than this never shows the shield: most refreshes are invisible and should stay so. */
const val REFRESH_SHIELD_DELAY_MS = 300L

/**
 * `true` only once the source has been true for [delayMs] without a break; `false` passes straight through, so the
 * shield leaves the moment the refresh ends. A 100 ms refresh never emits `true` at all.
 */
@OptIn(FlowPreview::class)
fun Flow<Boolean>.showAfter(delayMs: Long = REFRESH_SHIELD_DELAY_MS): Flow<Boolean> =
    debounce { if (it) delayMs else 0L }.distinctUntilChanged()
