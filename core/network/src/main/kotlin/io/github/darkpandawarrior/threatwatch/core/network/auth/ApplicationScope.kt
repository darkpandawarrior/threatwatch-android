package io.github.darkpandawarrior.threatwatch.core.network.auth

import javax.inject.Qualifier

/** A process-lifetime [kotlinx.coroutines.CoroutineScope] for work that must outlive any screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
