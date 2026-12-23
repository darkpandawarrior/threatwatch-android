package io.github.darkpandawarrior.threatwatch.core.data.ask

import androidx.annotation.Keep
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.ExperimentalGenAiApi
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.GenerateTypedContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generateTypedContentRequest
import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelFailure
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelTask
import io.github.darkpandawarrior.threatwatch.core.domain.ask.PhoneModel
import io.github.darkpandawarrior.threatwatch.core.domain.ask.PhoneStatus
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ProposedLine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ProposedQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

// @Keep: the SDK builds these from the answer by their names, which R8 would otherwise change.
@Keep
@Generable(description = "Filters for a news feed")
data class QueryAnswer(
    @Guide(description = "Names from the known list that the request asks for")
    val names: List<String>,
    @Guide(description = "Ransomware stories", enumValues = ["only", "exclude", "any"])
    val ransomware: String,
    @Guide(description = "Words copied from the request to search for, or empty")
    val text: String,
)

@Keep
@Generable(description = "One sentence and the stories it came from")
data class BriefSentence(
    @Guide(description = "One short sentence")
    val text: String,
    @Guide(description = "Ids of the stories the sentence came from")
    val storyIds: List<String>,
)

@Keep
@Generable(description = "What is new")
data class BriefAnswer(
    @Guide(description = "At most three sentences", maxItems = 3)
    val sentences: List<BriefSentence>,
)

/**
 * [PhoneModel] over the ML Kit GenAI Prompt API. The requests carry text and an answer schema, never a tool. Nothing
 * here logs, and the SDK's exceptions are turned into [ModelFailure] without their messages.
 */
@Singleton
@OptIn(ExperimentalGenAiApi::class)
class MlKitPhoneModel
    @Inject
    constructor() : PhoneModel {
        private val client by lazy { Generation.getClient() }

        override suspend fun status(): PhoneStatus =
            sdk {
                when (client.checkStatus()) {
                    FeatureStatus.AVAILABLE -> PhoneStatus.Available
                    FeatureStatus.DOWNLOADABLE -> PhoneStatus.Downloadable
                    FeatureStatus.DOWNLOADING -> PhoneStatus.Downloading
                    else -> PhoneStatus.Unavailable
                }
            }

        override suspend fun structuredOutput(): Boolean = sdk { client.isStructuredOutputFeatureAvailable() }

        override suspend fun name(): String = sdk { client.getBaseModelName() }

        override fun download(): Flow<Long> =
            flow {
                client.download().collect { status ->
                    when (status) {
                        is DownloadStatus.DownloadProgress -> emit(status.totalBytesDownloaded)
                        is DownloadStatus.DownloadFailed -> throw status.e.asFailure()
                        else -> Unit
                    }
                }
            }

        override suspend fun tokenLimit(): Int = sdk { client.getTokenLimit() }

        override suspend fun countTokens(
            task: ModelTask,
            prompt: String,
        ): Int =
            sdk {
                when (task) {
                    ModelTask.Query -> client.countTokens(queryRequest(prompt))
                    ModelTask.Brief -> client.countTokens(briefRequest(prompt))
                }.totalTokens
            }

        override suspend fun proposeQuery(prompt: String): ProposedQuery =
            sdk {
                val answer = client.generateContent(queryRequest(prompt)).candidates.first().response ?: noAnswer()
                ProposedQuery(answer.names, answer.ransomware, answer.text)
            }

        override suspend fun proposeBrief(prompt: String): List<ProposedLine> =
            sdk {
                val answer = client.generateContent(briefRequest(prompt)).candidates.first().response ?: noAnswer()
                answer.sentences.map { ProposedLine(it.text, it.storyIds) }
            }

        private fun noAnswer(): Nothing = throw ModelFailure(ModelFailure.Kind.Other)

        private fun request(prompt: String): GenerateContentRequest =
            generateContentRequest(TextPart(prompt)) {
                temperature = TEMPERATURE
                candidateCount = 1
                maxOutputTokens = PhoneModel.ANSWER_TOKENS
            }

        private fun queryRequest(prompt: String): GenerateTypedContentRequest<QueryAnswer> =
            generateTypedContentRequest(request(prompt), QueryAnswer::class)

        private fun briefRequest(prompt: String): GenerateTypedContentRequest<BriefAnswer> =
            generateTypedContentRequest(request(prompt), BriefAnswer::class)

        private inline fun <T> sdk(call: () -> T): T =
            try {
                call()
            } catch (e: GenAiException) {
                throw e.asFailure()
            }

        private fun GenAiException.asFailure(): ModelFailure {
            val kind =
                when (errorCode) {
                    GenAiException.ErrorCode.BUSY -> ModelFailure.Kind.Busy
                    GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> ModelFailure.Kind.Quota
                    GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED -> ModelFailure.Kind.Background
                    else -> ModelFailure.Kind.Other
                }
            return ModelFailure(kind, retryDelay)
        }

        private companion object {
            /** Low: the answer is checked against its source, so variety only costs sentences. */
            const val TEMPERATURE = 0.2f
        }
    }
