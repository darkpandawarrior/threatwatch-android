/*
 * Copyright (C) 2020 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Adapted from codelab-android-paging/advanced/end/app/src/main/java/com/example/android/codelabs/paging/data/
// GithubRemoteMediator.kt, changes: the API offset is the stored key instead of a page number; no prepend; a
// freshness window; offline fallback and error mapping.

package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.paging.RemoteMediator.InitializeAction
import androidx.paging.RemoteMediator.MediatorResult
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.FeedDao
import io.github.darkpandawarrior.threatwatch.core.database.RemoteKeysEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryCardEntity
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Keeps the Room cache of the unfiltered feed in step with the server (the Paging codelab's
 * `GithubRemoteMediator`, with the API's offset as the key instead of a page number). Room is the single
 * source of truth for the list; the network only ever writes to it.
 *
 *  - REFRESH reloads from offset 0 and replaces the whole cache in one transaction.
 *  - APPEND resumes at the stored `nextOffset`; a null one means the end was already reached.
 *  - PREPEND never happens: the feed only grows downward.
 *
 * [headLock] is held while the saved feed is written, so a load never lands in the middle of another writer's
 * read and write. Never while the server is being asked. [clears] moves when sign-out deletes the cache, and an
 * answer asked for before that is not saved.
 *
 * [onTotal] gets the server's `count` (or the cached row count when offline); [onFreshness] says whether
 * the rows on screen are live or an offline fallback.
 */
@OptIn(ExperimentalPagingApi::class)
internal class FeedRemoteMediator(
    private val api: ThreatWatchApi,
    private val dao: FeedDao,
    private val reporter: ErrorReporter,
    private val now: () -> Long,
    private val onTotal: (Int) -> Unit,
    private val onFreshness: (FeedFreshness) -> Unit,
    private val onHeadSaved: () -> Unit = {},
    private val headLock: Mutex = Mutex(),
    private val clears: () -> Int = { 0 },
) : RemoteMediator<Int, StoryCardEntity>() {
    /**
     * A cache younger than [FRESH_FOR_MS] is shown as is, with no network call at launch; an older (or
     * missing, or future-dated) one is refreshed straight away while the old rows stay on screen.
     */
    override suspend fun initialize(): InitializeAction {
        val keys = dao.remoteKeys(FEED_KEY) ?: return InitializeAction.LAUNCH_INITIAL_REFRESH
        onTotal(keys.total)
        val age = now() - keys.lastRefreshedAt
        return if (age in 0 until FRESH_FOR_MS) InitializeAction.SKIP_INITIAL_REFRESH else InitializeAction.LAUNCH_INITIAL_REFRESH
    }

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, StoryCardEntity>,
    ): MediatorResult {
        if (loadType == LoadType.PREPEND) return MediatorResult.Success(endOfPaginationReached = true)
        val asked = clears()
        // The list this page is to follow, as it is before the server is asked.
        val before = if (loadType == LoadType.APPEND) headLock.withLock { saved() } else null
        val offset = if (before == null) 0 else before.first ?: return MediatorResult.Success(endOfPaginationReached = true)
        return when (val result = apiCall { api.getFeed(limit = state.config.pageSize, offset = offset) }) {
            is NetworkResult.Failure -> {
                if (result.error == NetworkError.NoConnection) reportOffline()
                MediatorResult.Error(DataException(reporter.convert(result.error, "feed")))
            }
            is NetworkResult.Success -> {
                val page = result.value
                val stamp = now()
                val next = nextOffset(offset, page.items.size, page.hasNext)
                val rows = page.items.mapIndexed { i, dto -> dto.toEntity(position = offset + i, cachedAt = stamp) }
                headLock.withLock {
                    // Signed out while the server was answering.
                    if (asked != clears()) return MediatorResult.Error(DataException(DataError.Network.Unauthorized))
                    // Replaced or added to while the server was answering: the offset no longer joins up, so ask again.
                    if (before != null && before != saved()) return@withLock false
                    if (loadType == LoadType.REFRESH) {
                        dao.replaceAll(rows, RemoteKeysEntity(FEED_KEY, next, page.count, lastRefreshedAt = stamp))
                        onHeadSaved()
                    } else {
                        // An append is not a refresh: the freshness clock keeps the time of the last refresh.
                        val refreshedAt = dao.remoteKeys(FEED_KEY)?.lastRefreshedAt ?: stamp
                        dao.append(rows, RemoteKeysEntity(FEED_KEY, next, page.count, lastRefreshedAt = refreshedAt))
                    }
                    true
                }.also { written -> if (!written) return load(loadType, state) }
                onTotal(page.count)
                onFreshness(FeedFreshness.Live)
                MediatorResult.Success(endOfPaginationReached = next == null)
            }
        }
    }

    /** Where the next page starts, and the rows it would follow. */
    private suspend fun saved(): Pair<Int?, List<String>> =
        dao.remoteKeys(FEED_KEY)?.nextOffset to dao.head(Int.MAX_VALUE).map { it.activityKey }

    /** Offline with cached rows: flag it and count them. With nothing cached the screen shows its own error state. */
    private suspend fun reportOffline() {
        val keys = dao.remoteKeys(FEED_KEY) ?: return
        val cached = dao.count()
        if (cached == 0) return
        onTotal(cached)
        onFreshness(FeedFreshness.Offline(Instant.ofEpochMilli(keys.lastRefreshedAt)))
    }

    companion object {
        val FRESH_FOR_MS: Long = TimeUnit.MINUTES.toMillis(15)
    }
}
