package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The latest known server copy of each subscription, shared by the list and the detail screen. Fed from
 * every list page, create and patch response. The API has no "get one subscription" call, so this is also
 * where the detail screen reads from.
 *
 * A write older than what is held (by the server's `updated_at`) is ignored, so a slow list page cannot
 * undo a patch that completed meanwhile.
 */
@Singleton
class SubscriptionCache
    @Inject
    constructor() {
        private val _state = MutableStateFlow<Map<String, Subscription>>(emptyMap())
        val state: StateFlow<Map<String, Subscription>> = _state.asStateFlow()

        operator fun get(id: String): Subscription? = _state.value[id]

        fun observe(id: String): Flow<Subscription?> = state.map { it[id] }.distinctUntilChanged()

        fun put(subscription: Subscription) = putAll(listOf(subscription))

        fun putAll(subscriptions: Collection<Subscription>) {
            if (subscriptions.isEmpty()) return
            _state.update { current ->
                var next = current
                for (incoming in subscriptions) {
                    val held = next[incoming.id]
                    if (held == null || !incoming.updatedAt.isBefore(held.updatedAt)) next = next + (incoming.id to incoming)
                }
                next
            }
        }

        fun remove(id: String) = _state.update { it - id }

        fun clear() {
            _state.value = emptyMap()
        }
    }
