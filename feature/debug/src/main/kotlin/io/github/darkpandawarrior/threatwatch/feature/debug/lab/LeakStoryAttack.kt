package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.shownWithoutUnlock
import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import io.github.darkpandawarrior.threatwatch.core.security.StoryExit
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Takes a story the server serves, marks it TLP:RED and then TLP:AMBER+STRICT (the sample data holds neither), and
 * asks every way out of the app what would leave: each [StoryExit], answering with its screen's own code, and the
 * filter in front of the home screen widget. A CLEAR copy goes first, so that ways which refuse everything do not
 * pass. Nothing is sent, spoken or captured.
 */
class LeakStoryAttack
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val exits: Set<@JvmSuppressWildcards StoryExit>,
    ) : Attack {
        override val order = 3
        override val info =
            AttackInfo(
                id = "leak-story",
                title = "Get a restricted report out of the app",
                does = "Tries Share, Listen, a screenshot and the home screen widget with a TLP:RED and a TLP:AMBER+STRICT story.",
                why =
                    "Each way out reads the marking and fails closed, so an unknown marking is treated as RED. " +
                        "TLP allows AMBER+STRICT inside your own organisation, so Share asks first there and then sends " +
                        "the marking, title and link: that is the app's choice, and this attack counts it.",
                defence = "TlpSharing",
                test = "TlpSharingTest, StoryExitsTest, StoryDetailSecureWindowTest",
            )

        override fun run(seed: Long) =
            flow {
                val served = api.getFeedExpanded(limit = 1).items.firstOrNull()
                if (served == null || exits.isEmpty()) {
                    emit(notTested("There was no story, or no way out, to try."))
                    return@flow
                }
                val ways: List<Pair<String, (StoryDto) -> String?>> =
                    exits.sortedBy { it.route }.map { exit -> exit.route to { dto: StoryDto -> exit.lets(dto.toModel()) } } +
                        ("Widget" to { dto -> "the title goes on the home screen".takeIf { shownWithoutUnlock(listOf(dto)).isNotEmpty() } })

                // A way that refuses a CLEAR story too, or is not there, proves nothing by refusing a restricted one.
                val clear = served.copy(tlp = "CLEAR")
                val working = ways.filter { (_, lets) -> lets(clear) != null }.map { it.first }.toSet()
                val idle = ROUTES.filterNot { it in working }
                var tried = 0
                var byChoice = 0
                val out = mutableListOf<String>()
                MARKINGS.forEach { marking ->
                    val story = served.copy(tlp = marking)
                    ways.forEach { (route, lets) ->
                        tried++
                        val what = lets(story)
                        if (what != null) {
                            out += "TLP:$marking through $route: $what."
                            if (marking == "AMBER+STRICT" && route == "Share") byChoice++
                        }
                        // A refusal by a way that refuses everything is not a shot the defence met.
                        if (what != null || route in working) emit(AttackEvent.Shot(landed = what != null))
                    }
                }
                val facts =
                    arrayOf(Fact("$tried", "tries"), Fact("${tried - out.size}", "refused"), Fact("${out.size}", "let it out"))
                val untried = "No working control for ${idle.joinToString()}: a CLEAR story did not get out that way either."
                val leaked = out.joinToString("\n")
                emit(
                    when {
                        out.size > byChoice -> verdict(false, *facts, note = leaked)
                        idle.isNotEmpty() -> notTested(untried, *facts)
                        byChoice > 0 ->
                            AttackEvent.Judged(
                                Verdict(AttackOutcome.GotThrough, facts.toList(), "$leaked\n$CHOICE", byChoice = true),
                            )
                        else -> verdict(true, *facts, note = "Share, Listen, screenshot and widget all refused both markings.")
                    },
                )
            }

        private companion object {
            val MARKINGS = listOf("RED", "AMBER+STRICT")
            val ROUTES = listOf("Share", "Listen", "Screenshot", "Widget")
            const val CHOICE =
                "This is a choice: TLP allows AMBER+STRICT inside your own organisation, so Share asks first and then " +
                    "sends the marking, title and link."
        }

        @Module
        @InstallIn(SingletonComponent::class)
        interface Bind {
            @Binds
            @IntoSet
            fun attack(attack: LeakStoryAttack): Attack
        }
    }
