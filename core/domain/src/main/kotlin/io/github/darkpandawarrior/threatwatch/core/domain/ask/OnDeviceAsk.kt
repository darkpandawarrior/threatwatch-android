package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.model.Story
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration

private val ANSWER_WITHIN = 30.seconds
private val BACK_OFF = 2.seconds
private val LONGEST_BACK_OFF = 5.seconds
private const val LINES = 3
private const val LINE_CHARS = 300
private const val SHOWN_DROPPED = 5
private const val DROPPED_CHARS = 40

/**
 * [AskEngine] on this phone: the model proposes, plain code checks, and plain code alone answers whenever the model
 * cannot. Nothing here logs: a prompt holds story text and typed words.
 */
class OnDeviceAsk(
    private val phone: PhoneModel,
    private val stories: AskStories,
    private val clock: Clock,
    private val zone: () -> ZoneId,
) : AskEngine,
    AskMemory {
    private val _model = MutableStateFlow<ModelState>(ModelState.Unsupported)
    override val model: StateFlow<ModelState> = _model.asStateFlow()

    private data class Remembered(val keys: Set<String>, val byModel: Boolean, val brief: Brief)

    @Volatile
    private var remembered: Remembered? = null

    /** Moved on by [forget], so a brief asked for before a sign-out is not kept after it. */
    @Volatile
    private var forgotten = 0

    private val briefing = Mutex()

    override fun forget() {
        forgotten++
        remembered = null
    }

    override suspend fun refreshModel() {
        _model.value =
            attempt {
                when (phone.status()) {
                    PhoneStatus.Unavailable -> ModelState.Unsupported
                    PhoneStatus.Downloadable -> ModelState.Downloadable
                    PhoneStatus.Downloading -> ModelState.Downloading(0)
                    PhoneStatus.Available ->
                        if (phone.structuredOutput()) ModelState.Ready(phone.name()) else ModelState.Unsupported
                }
            } ?: _model.value.takeIf { it == ModelState.Resting } ?: ModelState.Unsupported
    }

    /** Only after the user agreed, and only when the phone says the model can be fetched. */
    override suspend fun downloadModel() {
        if (_model.value != ModelState.Downloadable) return
        _model.value = ModelState.Downloading(0)
        try {
            phone.download().collect { _model.value = ModelState.Downloading(it) }
        } catch (e: CancellationException) {
            _model.value = ModelState.Downloadable
            throw e
        } catch (_: Exception) {
            // The state read below says whether it can be asked for again.
        }
        refreshModel()
    }

    override suspend fun understand(words: String): Understood {
        val vocabulary = stories.vocabulary()
        val now = clock.instant()
        val zone = zone()
        val plain = understandByRules(words, vocabulary, now, zone)
        if (_model.value !is ModelState.Ready || words.isBlank()) return plain
        val proposed =
            attempt {
                val prompt = queryPrompt(words, vocabulary)
                if (fits(ModelTask.Query, prompt)) phone.proposeQuery(prompt) else null
            } ?: return plain
        return checked(proposed, words, plain, NameIndex(vocabulary), now, zone)
    }

    /**
     * The plain reading plus what the model adds that holds up: names the server offers, a ransomware choice the words
     * speak of, and search text copied from the words. A model that adds nothing changes nothing.
     */
    private fun checked(
        proposed: ProposedQuery,
        words: String,
        plain: Understood,
        index: NameIndex,
        now: Instant,
        zone: ZoneId,
    ): Understood {
        val refused = plain.dropped.filter { it.startsWith("not ") }.mapNotNull { index.find(it.removePrefix("not ")) }
        val found = proposed.names.map { it to index.find(it) }
        val unknown = found.filter { it.second == null }.map { it.first.take(DROPPED_CHARS) }.take(SHOWN_DROPPED)
        val entities = plain.query.filters.entities
        val already =
            entities.values.flatMap { (field, values) -> values.map { KnownName.OfField(field, it) } } +
                listOfNotNull(plain.query.sectionKey?.let { KnownName.OfSection(it) })
        val added = found.mapNotNull { it.second }.distinct() - already.toSet() - refused.toSet()
        val speaksOfRansom = RANSOM_WORDS.containsMatchIn(words)
        val ransomware =
            plain.query.filters.ransomware
                ?: when (proposed.ransomware) {
                    "only" -> true.takeIf { speaksOfRansom }
                    "exclude" -> false.takeIf { speaksOfRansom }
                    else -> null
                }
        if (added.isEmpty() && ransomware == plain.query.filters.ransomware) return plain

        val text = proposed.text.trim().takeIf { it.isNotEmpty() && words.contains(it, ignoreCase = true) }.orEmpty()
        val query = queryOf(already + added, ransomware, plain.query.filters.cves, readFixed(words, now, zone), text)
        // ponytail: words plain code did not know are taken as explained by the names the model added.
        val dropped = plain.dropped.filter { it.startsWith("not ") } + unknown
        return Understood(query, dropped.distinct(), AskSource.Model)
    }

    override suspend fun brief(storyKeys: List<String>): Brief =
        briefing.withLock {
            val keys = storyKeys.toSet()
            val byModel = _model.value is ModelState.Ready
            remembered?.takeIf { it.keys == keys && it.byModel == byModel }?.let { return@withLock it.brief }
            val asked = forgotten
            val read = stories.briefable(storyKeys)
            val brief = (if (byModel) modelBrief(read.stories) else null) ?: briefByRules(read.stories)
            // A brief of a partly loaded set is not kept, so the next look reads again.
            if (read.complete && asked == forgotten) remembered = Remembered(keys, byModel, brief)
            brief
        }

    /** Null when the model could not be used. */
    private suspend fun modelBrief(all: List<Story>): Brief? {
        if (all.isEmpty()) return null
        var read = all
        val proposed =
            attempt {
                // The oldest stories are left out until prompt and answer fit.
                while (read.isNotEmpty() && !fits(ModelTask.Brief, briefPrompt(read))) read = read.dropLast(1)
                if (read.isEmpty()) null else phone.proposeBrief(briefPrompt(read))
            } ?: return null
        val byId = read.withIndex().associate { (index, story) -> storyId(index) to story }
        val known = knownNames(stories.vocabulary(), read)
        var removed = 0
        val lines =
            proposed.mapNotNull { line ->
                val cited = line.storyIds.distinct().mapNotNull(byId::get)
                val text = line.text.trim()
                if (text.length <= LINE_CHARS && text.isNotEmpty() && grounded(text, cited, known)) {
                    BriefLine(text, cited.map { it.activityKey })
                } else {
                    removed++
                    null
                }
            }.take(LINES)
        if (lines.isEmpty()) return briefByRules(all).copy(removed = removed)
        return Brief(lines, removed, AskSource.Model)
    }

    private suspend fun fits(
        task: ModelTask,
        prompt: String,
    ): Boolean = phone.countTokens(task, prompt) <= phone.tokenLimit() - PhoneModel.ANSWER_TOKENS

    /** One model call, or null to use plain code. A busy model is asked once more. Cancellation goes to the caller. */
    private suspend fun <T : Any> attempt(call: suspend () -> T?): T? {
        var backedOff = false
        while (true) {
            try {
                return withTimeoutOrNull(ANSWER_WITHIN) { call() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ModelFailure) {
                if (e.kind == ModelFailure.Kind.Busy && !backedOff) {
                    backedOff = true
                    delay(e.retryAfter?.toKotlinDuration()?.coerceAtMost(LONGEST_BACK_OFF) ?: BACK_OFF)
                    continue
                }
                if (e.kind != ModelFailure.Kind.Other) _model.value = ModelState.Resting
                return null
            } catch (_: Exception) {
                return null
            }
        }
    }

    private companion object {
        val RANSOM_WORDS = Regex("(?i)ransom|extort|encrypt|locker")
    }
}
