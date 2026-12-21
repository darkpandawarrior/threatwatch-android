package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [NewsRepository] over Retrofit. No `withContext(Dispatchers.IO)` anywhere: Retrofit's suspend functions
 * are main-safe, and the mapping is cheap.
 */
@Singleton
class NewsRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val reporter: ErrorReporter,
    ) : NewsRepository {
        private val total = MutableStateFlow<Int?>(null)
        override val feedTotal: StateFlow<Int?> = total.asStateFlow()

        override fun feed(query: FeedQuery): Flow<PagingData<StoryCard>> =
            Pager(
                // initialLoadSize == pageSize keeps offset == position, which FeedPagingSource relies on.
                config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, prefetchDistance = PREFETCH, enablePlaceholders = false),
                pagingSourceFactory = { FeedPagingSource(api, query, reporter) { total.value = it } },
            ).flow

        override suspend fun sections(): Outcome<List<Section>> =
            reporter.outcome("sections", { api.getSections() }) { dto -> dto.items.map { it.toModel() } }

        override suspend fun story(key: String): Outcome<Story> = reporter.outcome("story", { api.getStory(key) }) { it.toModel() }

        override suspend fun filterOptions(
            field: FilterField,
            prefix: String,
        ): Outcome<List<FilterOption>> =
            reporter.outcome("filter-options", { api.getFilterOptions(field.wireName, q = prefix.trim().ifEmpty { null }) }) { dto ->
                dto.items.map { it.toModel() }
            }

        private companion object {
            const val PAGE_SIZE = 20
            const val PREFETCH = 8
        }
    }
