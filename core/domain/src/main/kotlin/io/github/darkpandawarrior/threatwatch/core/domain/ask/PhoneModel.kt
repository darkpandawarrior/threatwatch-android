package io.github.darkpandawarrior.threatwatch.core.domain.ask

import kotlinx.coroutines.flow.Flow
import java.time.Duration

enum class PhoneStatus { Unavailable, Downloadable, Downloading, Available }

enum class ModelTask { Query, Brief }

/** What the model proposed for typed words. None of it is used before it has been checked. */
data class ProposedQuery(
    val names: List<String> = emptyList(),
    /** "only", "exclude" or anything else for both. */
    val ransomware: String = "",
    val text: String = "",
)

/** One proposed sentence and the ids it says it came from. */
data class ProposedLine(
    val text: String,
    val storyIds: List<String>,
)

class ModelFailure(
    val kind: Kind,
    val retryAfter: Duration? = null,
) : Exception(kind.name) {
    enum class Kind { Busy, Quota, Background, Other }
}

/**
 * The model SDK, as little of it as the engine needs. It takes text and returns values: there is no way to give the
 * model a tool through this. Calls throw [ModelFailure] for what the SDK reports.
 */
interface PhoneModel {
    suspend fun status(): PhoneStatus

    suspend fun structuredOutput(): Boolean

    suspend fun name(): String

    /** Emits the bytes fetched so far and completes when the model is in place. */
    fun download(): Flow<Long>

    /** Tokens for the prompt and the answer together. */
    suspend fun tokenLimit(): Int

    suspend fun countTokens(
        task: ModelTask,
        prompt: String,
    ): Int

    suspend fun proposeQuery(prompt: String): ProposedQuery

    suspend fun proposeBrief(prompt: String): List<ProposedLine>

    companion object {
        /** The most tokens an answer may take. */
        const val ANSWER_TOKENS = 256
    }
}

/** For sign-out: what the engine remembers of the account is forgotten. */
fun interface AskMemory {
    fun forget()
}
