package io.github.darkpandawarrior.threatwatch.core.data.subscription

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/**
 * A stand-in for the application scope. Not `backgroundScope`: `advanceUntilIdle` ignores background
 * work, and the code under test runs entirely in this scope.
 */
fun TestScope.appScope(): CoroutineScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
