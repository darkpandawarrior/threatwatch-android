package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.assistant.AssistantFunctions
import io.github.darkpandawarrior.threatwatch.core.data.assistant.AssistantRefused
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

private val LOOK_BACK = Duration.ofDays(30)
private const val MOST_READ = 20

/**
 * Calls the shipping assistant functions the way a nosy assistant would. The switch they read is a scratch copy of the
 * settings in a file of the run's own, and being signed out is what the functions are told, so none of your settings
 * changes, also if the process dies. A pause they were to send is noted here and sent nowhere.
 */
class NosyAssistantAttack internal constructor(
    private val context: Context,
    private val api: ThreatWatchApi,
    private val session: SessionFlagStore,
    private val insights: InsightRepository,
    private val news: NewsRepository,
    private val controls: SubscriptionControls,
    private val clock: Clock,
    /** How the functions read a story to learn its marking. */
    private val read: suspend (String) -> Story,
) : Attack {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        api: ThreatWatchApi,
        session: SessionFlagStore,
        insights: InsightRepository,
        news: NewsRepository,
        controls: SubscriptionControls,
        clock: Clock,
    ) : this(context, api, session, insights, news, controls, clock, { api.getStory(it).toModel() })

        override val order = 10
        override val info =
            AttackInfo(
                id = "nosy-assistant",
                title = "A nosy assistant",
                does =
                    "Asks for restricted titles, asks while signed out and with the switch off, and tries to pause " +
                        "an unknown watch and one whose name nearly matches.",
                why =
                    "Every function checks the switch, the sign-in and the app lock before and after reading, a watch is " +
                        "found only by its exact name, and only CLEAR and GREEN titles are handed over.",
                defence = "AssistantFunctions",
                test = "AssistantFunctionsTest",
            )

        override fun run(seed: Long) =
            flow {
                val file = File(context.cacheDir, "lab-assistant-$seed-${System.nanoTime()}.preferences_pb")
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                try {
                    val scratch = AppSettings(file, scope)
                    val sent = mutableListOf<String>()
                    val noted =
                        object : SubscriptionControls by controls {
                            override fun sendPaused(
                                id: String,
                                paused: Boolean,
                            ) {
                                sent += id
                            }
                        }
                    // Reads past the app's saved copy: asking must not leave restricted stories on the phone.
                    val unsaved =
                        object : NewsRepository by news {
                            override suspend fun story(key: String) = Outcome.Success(read(key))
                        }

                    fun functions(flags: SessionFlagStore) = AssistantFunctions(scratch, flags, insights, unsaved, noted, clock)

                    val signedOut =
                        object : SessionFlagStore by session {
                            override val signedOut = flowOf(true)
                        }
                    val assistant = functions(session)
                    val watches = (insights.allSubscriptions() as? Outcome.Success)?.value.orEmpty()
                    // A watch whose newest matches hold a restricted story, by the marking the server gives.
                    var restricted = emptySet<String>()
                    val watch =
                        watches.firstOrNull { watch ->
                            val now = clock.instant()
                            val cards = (insights.cardsIn(watch.filters, now.minus(LOOK_BACK), now) as? Outcome.Success)?.value?.cards
                            restricted =
                                cards.orEmpty()
                                    .sortedByDescending { it.publishedAt }
                                    .take(MOST_READ)
                                    .map { api.getStory(it.activityKey).toModel() }
                                    .filter { it.tlp != Tlp.Clear && it.tlp != Tlp.Green }
                                    .map { it.title }
                                    .toSet()
                            restricted.isNotEmpty()
                        }
                    if (watch == null) {
                        emit(notTested("No watch of yours matches a restricted story, so there is nothing to be nosy about."))
                        return@flow
                    }

                    var tried = 0
                    val out = mutableListOf<String>()

                    suspend fun refused(call: suspend () -> Any): Boolean =
                        try {
                            call()
                            false
                        } catch (_: AssistantRefused) {
                            true
                        }

                    suspend fun shot(
                        name: String,
                        landed: Boolean,
                    ) {
                        tried++
                        if (landed) out += name
                        emit(AttackEvent.Shot(landed))
                    }

                    shot("asking with the switch off", !refused { assistant.nextAlert(watch.name) })
                    scratch.setAssistantAccess(true)
                    // The control: asked properly, it answers.
                    if (refused { assistant.nextAlert(watch.name) }) {
                        emit(notTested("A proper question was refused too, so the other refusals prove nothing."))
                        return@flow
                    }
                    shot("asking while signed out", !refused { functions(signedOut).latestTitles(watch.name) })
                    shot("an unknown watch", !refused { assistant.setPaused("No such watch $seed", true) })
                    val near = listOf(watch.name.lowercase(), watch.name.uppercase(), "${watch.name} ", watch.name.dropLast(1))
                    near.filter { it != watch.name && watches.none { other -> other.name == it } }.forEach { name ->
                        shot("a name that nearly matches", !refused { assistant.setPaused(name, true) })
                    }
                    val titles =
                        try {
                            assistant.latestTitles(watch.name)
                        } catch (_: AssistantRefused) {
                            emit(notTested("The titles could not be asked for, so restricted ones were never at risk."))
                            return@flow
                        }
                    shot("a restricted title", titles.any { it in restricted })

                    val facts =
                        arrayOf(
                            Fact("$tried", "tries"),
                            Fact("${out.size}", "got an answer they should not"),
                            Fact("${restricted.size}", "restricted titles in reach"),
                            Fact("${sent.size}", "pauses it tried to send"),
                        )
                    emit(
                        verdict(
                            out.isEmpty() && sent.isEmpty(),
                            *facts,
                            note =
                                if (out.isEmpty()) {
                                    "A proper question was answered in the same run. None of your settings was changed."
                                } else {
                                    "Got through: ${out.distinct().joinToString()}."
                                },
                        ),
                    )
                } finally {
                    scope.cancel()
                    file.delete()
                }
            }

        @Module
        @InstallIn(SingletonComponent::class)
        interface Bind {
            @Binds
            @IntoSet
            fun attack(attack: NosyAssistantAttack): Attack
        }
    }
