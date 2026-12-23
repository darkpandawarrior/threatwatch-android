package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The most stories one brief reads. */
const val BRIEF_STORIES = 20

private const val AT_ONCE = 4

/** Restricted stories are already gone. [complete] is false when a story could not be loaded. */
data class ReadStories(
    val stories: List<Story>,
    val complete: Boolean,
)

/** What both engines read from the server. A part that cannot be loaded is left out, not guessed. */
class AskStories(private val news: NewsRepository) {
    suspend fun vocabulary(): Vocabulary =
        coroutineScope {
            val sections = async { news.sections().orNull().orEmpty() }
            val options =
                FilterField.entries
                    .filter { it != FilterField.Categories }
                    .map { field -> async { field to news.filterOptions(field).orNull().orEmpty() } }
                    .awaitAll()
                    .toMap()
            Vocabulary(sections.await(), options)
        }

    /** The stories of [keys] that may be briefed, in the order given. */
    suspend fun briefable(keys: List<String>): ReadStories =
        coroutineScope {
            val wanted = keys.distinct().take(BRIEF_STORIES)
            val loaded =
                wanted
                    .chunked(AT_ONCE)
                    .flatMap { chunk -> chunk.map { async { news.story(it).orNull() } }.awaitAll() }
                    .filterNotNull()
            ReadStories(loaded.filter { it.mayBeBriefed }, complete = loaded.size == wanted.size)
        }

    private fun <T> Outcome<T>.orNull(): T? = (this as? Outcome.Success)?.value
}
