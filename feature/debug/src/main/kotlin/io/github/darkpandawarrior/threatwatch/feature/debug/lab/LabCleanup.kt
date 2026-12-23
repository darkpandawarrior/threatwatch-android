package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import javax.inject.Inject

/** Starts the window id of every alert the lab posts, so the notifications themselves say which are the lab's. */
internal const val LAB_WINDOWS = "1ab00000-0000-4000-8000-"

/**
 * Takes down the lab's alerts. The app also calls it on start: everything else an attack changes is in the process
 * and goes with it, but a notification outlives a process that died.
 */
class LabCleanup
    @Inject
    constructor(
        private val poster: AlertPoster,
    ) {
        fun run() {
            val left = poster.showing().filter { it.windowId.startsWith(LAB_WINDOWS) }
            if (left.isNotEmpty()) poster.remove(left)
        }
    }
