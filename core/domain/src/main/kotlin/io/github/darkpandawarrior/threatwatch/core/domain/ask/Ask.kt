package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import kotlinx.coroutines.flow.StateFlow

/** Who worked out an answer. The screen always says which. */
enum class AskSource { Model, Rules }

/** The model on this phone. Everything works in every state; only [Ready] uses the model. */
sealed interface ModelState {
    data object Unsupported : ModelState

    /** The phone can fetch the model. It is only fetched after the user agrees. */
    data object Downloadable : ModelState

    data class Downloading(val bytes: Long) : ModelState

    data class Ready(val name: String) : ModelState

    /** Over its quota or busy for now. */
    data object Resting : ModelState
}

/** What typed words mean as an ordinary feed query. [dropped] lists words or values the server does not know. */
data class Understood(
    val query: FeedQuery,
    val dropped: List<String>,
    val source: AskSource,
)

/** One sentence of the brief and the stories it came from. [storyKeys] is never empty. */
data class BriefLine(
    val text: String,
    val storyKeys: List<String>,
)

/** What changed since the last visit. [removed] counts sentences that failed the check against their stories. */
data class Brief(
    val lines: List<BriefLine>,
    val removed: Int,
    val source: AskSource,
)

/** Turns words into filters and new stories into a short brief. Never acts, never opens anything. */
interface AskEngine {
    val model: StateFlow<ModelState>

    suspend fun refreshModel()

    suspend fun downloadModel()

    suspend fun understand(words: String): Understood

    /** A brief of these stories, newest first. Restricted ones are left out before anything reads them. */
    suspend fun brief(storyKeys: List<String>): Brief
}
