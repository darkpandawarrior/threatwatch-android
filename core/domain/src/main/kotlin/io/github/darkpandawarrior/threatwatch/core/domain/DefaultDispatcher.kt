package io.github.darkpandawarrior.threatwatch.core.domain

import javax.inject.Qualifier

/** The dispatcher for work that only computes, so that it stays off the main thread. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
