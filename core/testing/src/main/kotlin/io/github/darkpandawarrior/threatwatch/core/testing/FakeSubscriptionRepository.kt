package io.github.darkpandawarrior.threatwatch.core.testing

import androidx.paging.PagingData
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.Instant
import java.time.ZoneId

/**
 * A scriptable [SubscriptionRepository]. Results come from the `*Result` lambdas (override per test), every call
 * lands in the call log, and [gates] makes a named call wait: put a [CompletableDeferred] under `"get"`,
 * `"delete"`, `"update"`, `"create"` or `"matches"` and the call suspends until the test completes it. That is
 * how a test gives one of two parallel loads latency without touching virtual time.
 */
class FakeSubscriptionRepository : SubscriptionRepository {
    /** What [subscriptions] shows; change it to simulate the server list changing. */
    val list = MutableStateFlow<List<Subscription>>(emptyList())

    val log = mutableListOf<String>()
    val getCalls = mutableListOf<String>()
    val createCalls = mutableListOf<SubscriptionDraft>()
    val updateCalls = mutableListOf<Pair<String, SubscriptionPatch>>()
    val deleteCalls = mutableListOf<String>()
    val matchesCalls = mutableListOf<String>()
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    var getResult: (String) -> Outcome<Subscription> = { id -> list.value.firstOrNull { it.id == id }?.let { Outcome.Success(it) } ?: Outcome.Failure(DataError.NotFound) }
    var createResult: (SubscriptionDraft) -> Outcome<Subscription> = { Outcome.Success(subscription("created")) }
    var updateResult: (String, SubscriptionPatch) -> Outcome<Subscription> = { id, _ -> Outcome.Success(subscription(id)) }
    var deleteResult: (String) -> Outcome<Unit> = { Outcome.Success(Unit) }
    var matchesFlow: (String) -> Flow<PagingData<StoryCard>> = { flowOf(PagingData.from(emptyList())) }

    /** The server's total for [matches]; null reports none, like a first page that has not landed. */
    var matchesTotal: (String) -> Int? = { null }

    override fun subscriptions(): Flow<PagingData<Subscription>> = list.map { PagingData.from(it) }

    override suspend fun get(id: String): Outcome<Subscription> {
        log += "get:$id"
        getCalls += id
        gates["get"]?.await()
        return getResult(id)
    }

    override fun observe(id: String): Flow<Subscription?> = list.map { all -> all.firstOrNull { it.id == id } }

    /** The times [refreshDue] was asked with. */
    val dueChecks = mutableListOf<Instant>()

    override suspend fun refreshDue(now: Instant) {
        dueChecks += now
    }

    override suspend fun create(draft: SubscriptionDraft): Outcome<Subscription> {
        log += "create"
        createCalls += draft
        gates["create"]?.await()
        return createResult(draft)
    }

    override suspend fun update(
        id: String,
        patch: SubscriptionPatch,
    ): Outcome<Subscription> {
        log += "update:$id"
        updateCalls += id to patch
        gates["update"]?.await()
        return updateResult(id, patch)
    }

    override suspend fun delete(id: String): Outcome<Unit> {
        log += "delete:$id"
        deleteCalls += id
        gates["delete"]?.await()
        val result = deleteResult(id)
        if (result is Outcome.Success) list.value = list.value.filterNot { it.id == id }
        return result
    }

    override fun matches(
        id: String,
        onTotal: ((Int) -> Unit)?,
    ): Flow<PagingData<StoryCard>> {
        log += "matches:$id"
        matchesCalls += id
        return matchesFlow(id).onStart { matchesTotal(id)?.let { onTotal?.invoke(it) } }
    }

    override suspend fun match(
        id: String,
        key: String,
    ): Outcome<Story> = Outcome.Failure(DataError.NotFound)

    val windowCalls = mutableListOf<Pair<String, String>>()
    var windowResult: (String, String) -> Outcome<WindowMatches> = { _, _ -> Outcome.Failure(DataError.NotFound) }

    override suspend fun windowMatches(
        subscriptionId: String,
        windowId: String,
    ): Outcome<WindowMatches> {
        windowCalls += subscriptionId to windowId
        gates["window"]?.await()
        return windowResult(subscriptionId, windowId)
    }
}

/** A weekly subscription with every other field fixed, so a test only names what it cares about. */
fun subscription(
    id: String,
    name: String = "Sub $id",
    isPaused: Boolean = false,
    cadence: Cadence = Cadence.Realtime,
    filters: SubscriptionFilters = SubscriptionFilters().with(FilterField.Categories, listOf("ransomware")),
    timezone: ZoneId = ZoneId.of("UTC"),
    nextFireAt: Instant? = null,
) = Subscription(
    id = id,
    name = name,
    filters = filters,
    cadence = cadence,
    timezone = timezone,
    nextFireAt = nextFireAt,
    isPaused = isPaused,
    createdAt = Instant.parse("2026-12-01T00:00:00Z"),
    updatedAt = Instant.parse("2026-12-01T00:00:00Z"),
)
