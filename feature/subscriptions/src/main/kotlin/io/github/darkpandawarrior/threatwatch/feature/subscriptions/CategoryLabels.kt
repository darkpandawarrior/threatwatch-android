package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Category ids to their section labels (`ransomware_activity` to "Ransomware Activity"), looked up once and shared
 * by the list and the detail. A failed lookup answers empty, so the ids show as they are, and is tried again next time.
 */
@Singleton
class CategoryLabels
    @Inject
    constructor(
        private val news: NewsRepository,
    ) {
        private val mutex = Mutex()
        private var known: Map<String, String>? = null

        suspend fun get(): Map<String, String> =
            mutex.withLock {
                known ?: when (val result = news.filterOptions(FilterField.Categories)) {
                    is Outcome.Success -> result.value.associate { it.value to it.label }.also { known = it }
                    is Outcome.Failure -> emptyMap()
                }
            }
    }
