package io.github.darkpandawarrior.threatwatch.core.domain.ask

import io.github.darkpandawarrior.threatwatch.core.model.FilterField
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

    /** [read] is a hash of the stories as they were read, so an edit or a new marking writes the brief again. */
    private data class Remembered(val keys: Set<String>, val read: Int, val byModel: Boolean, val brief: Brief)

    @Volatile
    private var remembered: Remembered? = null

    /**
     * Moved on by [forget], so a brief asked for before a sign-out is not kept after it. [kept] makes the look at it
     * and the write of [remembered] one step.
     */
    @Volatile
    private var forgotten = 0

    private val briefing = Mutex()
    private val kept = Any()

    override fun forget() {
        synchronized(kept) {
            forgotten++
            remembered = null
        }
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
     * speak of, and, when it adds no name, search text copied from the words. A model that adds nothing changes nothing.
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
        // Only what the reader typed is said back to them; a name the model made up is left out.
        val unknown =
            found
                .filter { (name, known) -> known == null && words.contains(name, ignoreCase = true) }
                .map { it.first.take(DROPPED_CHARS) }
                .take(SHOWN_DROPPED)
        val entities = plain.query.filters.entities
        val already =
            entities.values.flatMap { (field, values) -> values.map { KnownName.OfField(field, it) } } +
                listOfNotNull(plain.query.sectionKey?.let { KnownName.OfSection(it) })
        val added = found.mapNotNull { it.second }.filter(::mayBeAdded).distinct() - already.toSet() - refused.toSet()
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
        // The server matches text as one phrase, so words beside an added name would leave no story. They are said instead.
        val search = if (added.isEmpty()) text else ""
        val unused = listOf(text).filter { it.isNotEmpty() && added.isNotEmpty() && index.find(it) == null }
        val query = queryOf(already + added, ransomware, plain.query.filters.cves, readFixed(words, now, zone), search)
        // ponytail: words plain code did not know are taken as explained by the names the model added.
        val dropped = plain.dropped.filter { it.startsWith("not ") } + unknown + unused
        return Understood(query, dropped.distinct(), AskSource.Model)
    }

    override suspend fun brief(storyKeys: List<String>): Brief =
        briefing.withLock {
            val keys = storyKeys.toSet()
            val byModel = _model.value is ModelState.Ready
            val asked = forgotten
            val read = stories.briefable(storyKeys)
            val hash = read.stories.toSet().hashCode()
            remembered
                ?.takeIf { it.keys == keys && it.read == hash && it.byModel == byModel }
                ?.let { return@withLock it.brief }
            val written = if (byModel) modelBrief(read.stories, keys.size) else null
            val brief = written ?: briefByRules(read.stories, keys.size)
            // Not kept, so the next look tries again: a partly loaded set, and rules standing in for a model that failed.
            if (read.complete && (!byModel || written != null)) {
                synchronized(kept) { if (asked == forgotten) remembered = Remembered(keys, hash, byModel, brief) }
            }
            brief
        }

    /** Null when the model could not be used. */
    private suspend fun modelBrief(
        all: List<Story>,
        total: Int,
    ): Brief? {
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

                fun holds(by: List<Story>) = grounded(text, by, known, uncited = read - by.toSet())
                if (text.length <= LINE_CHARS && text.isNotEmpty() && holds(cited)) {
                    // A story that holds the whole sentence takes the credit, so naming a second one adds nothing.
                    val credited = cited.filter { holds(listOf(it)) }.ifEmpty { cited }
                    BriefLine(text, credited.map { it.activityKey })
                } else {
                    removed++
                    null
                }
            }.take(LINES)
        if (lines.isEmpty()) return briefByRules(all, total).copy(removed = removed)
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

    /**
     * A section, sector or country can be another word for what was typed. A group, a malware family or an id is a claim
     * about who or what, and nothing here can check a guess at one, so those count only when the reader typed them.
     */
    private fun mayBeAdded(name: KnownName): Boolean =
        when (name) {
            is KnownName.OfSection -> true
            is KnownName.OfField -> name.field == FilterField.TargetSectors || name.field == FilterField.TargetCountries
        }

    private companion object {
        val RANSOM_WORDS = Regex("(?i)ransom|extort|encrypt|locker")
    }
}
