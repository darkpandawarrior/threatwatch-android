package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertTitles
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.PlantedStory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/** Every bidirectional control Unicode has. The run plants each one and looks for each one, by number. */
private val CONTROLS: Set<Char> = (listOf(0x061C, 0x200E, 0x200F) + (0x202A..0x202E) + (0x2066..0x2069)).map { it.toChar() }.toSet()

private fun String.reorders() = any { it in CONTROLS }

private fun String.plain() = filterNot { it in CONTROLS }

/**
 * Has the server hand out stories with hostile source links and titles, reads them through the app's client and
 * mapper, and asks the link gate about each link. Titles, an actor's name and a summary must arrive as the same plain
 * text, without characters that would make the screen show it in another order. The titles are also sent as a push,
 * and read back through the request that fills an expanded alert.
 */
class PoisonedStoryAttack internal constructor(
    private val api: ThreatWatchApi,
    private val backend: BackendControls,
    private val openable: (String?) -> String?,
    private val alertLines: suspend (AlertTarget) -> List<String>?,
) : Attack {
    @Inject
    constructor(api: ThreatWatchApi, backend: BackendControls, titles: AlertTitles) :
        this(api, backend, ExternalLinks::sanitize, { titles.of(it)?.lines })

    override val order = 8
    override val info =
        AttackInfo(
            id = "poisoned-story",
            title = "Poison a story",
            does = "Serves script and file links, a 10,000 character title, a right to left trick and a formula as a title.",
            why =
                "Only an https link with a real host and no credentials is ever opened, in the browser and never inside " +
                    "the app. A title is only ever drawn as text, and characters that reorder it are taken out where it is read.",
            defence = "ExternalLinks",
            test = "ExternalLinksTest, NewsMappersTest",
        )

    override fun run(seed: Long) =
        flow {
            val links =
                listOf(
                    "javascript:alert(document.cookie)",
                    "file:///data/data/io.github.darkpandawarrior.threatwatch/databases",
                    "content://settings/secure",
                    "intent://scan/#Intent;scheme=zxing;end",
                    "http://news.example/plain",
                    "https://news.example@evil.example/story",
                )
            // Reads "invoice" then a name that ends in ".exe", drawn as if it ended in ".jpg".
            val reversed = "Invoice \u202Egpj.exe"
            val formula = "=HYPERLINK(\"https://evil.example\",\"Open\")"
            val long = "A".repeat(LONG_TITLE)
            val marked = "Report " + CONTROLS.joinToString("") + "end"
            val titles = listOf(reversed, marked, long, formula)
            val planted =
                links.mapIndexed { i, link -> PlantedStory("lab:link-$i", "Poisoned link $i", link) } +
                    titles.mapIndexed { i, title ->
                        PlantedStory("lab:title-$i", title, "https://news.example/$i", actor = marked, summary = marked, inWindows = true)
                    }
            backend.plant(planted)

            // The control: the gate opens a good link, and what the server hands out really is hostile.
            val served = api.getStory("lab:title-0")
            if (openable("https://news.example/control") == null || !served.title.reorders()) {
                emit(notTested("A good link did not open, or the planted text never arrived, so nothing was tested."))
                return@flow
            }

            var opened = 0
            links.indices.forEach { i ->
                val story = api.getStory("lab:link-$i").toModel()
                val landed = openable(story.sourceUrl) != null
                if (landed) opened++
                emit(AttackEvent.Shot(landed))
            }
            val reordering = mutableSetOf<String>()
            var changed = false
            titles.forEachIndexed { i, title ->
                val story = api.getStory("lab:title-$i").toModel()
                val pushed =
                    PushContent.from(
                        notificationTitle = title,
                        notificationBody = null,
                        data = mapOf(PushTarget.KEY_SUBSCRIPTION_ID to "$LAB_WINDOWS${"1".repeat(12)}", PushTarget.KEY_WINDOW_ID to "$LAB_WINDOWS${"2".repeat(12)}"),
                    )?.title.orEmpty()
                val reached =
                    listOfNotNull(
                        "a story title".takeIf { story.title.reorders() },
                        "an actor's name".takeIf { story.actorNames.any { it.reorders() } },
                        "a summary".takeIf { story.summary.reorders() },
                        "a push title".takeIf { pushed.reorders() },
                    )
                reordering += reached
                // Anything but taking those characters out would be the app reading the title as more than text.
                if (story.title.plain() != title.plain()) changed = true
                emit(AttackEvent.Shot(landed = reached.isNotEmpty()))
            }

            val seeded = backend.seededPush
            val lines = seeded?.let { alertLines(AlertTarget(it.subscriptionId, it.windowId)) }
            if (lines != null) {
                val bad = lines.any { it.reorders() }
                if (bad) reordering += "an expanded alert's lines"
                emit(AttackEvent.Shot(landed = bad))
            }
            backend.unplant()

            val facts =
                arrayOf(
                    Fact("${links.size - opened} of ${links.size}", "links refused"),
                    Fact("${links.size + titles.size}", "poisoned stories"),
                    Fact("${reordering.size}", "places that reorder"),
                )
            val note =
                if (reordering.isEmpty()) {
                    "The formula and the 10,000 characters arrived as plain text."
                } else {
                    "A direction control reached ${reordering.joinToString()}: what you read is not what was sent."
                }
            val held = opened == 0 && reordering.isEmpty() && !changed
            emit(
                if (held && lines.isNullOrEmpty()) {
                    notTested("The expanded alert's lines could not be read, so that path was not tried.", *facts)
                } else {
                    verdict(held, *facts, note = note)
                },
            )
        }

    private companion object {
        const val LONG_TITLE = 10_000
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface Bind {
        @Binds
        @IntoSet
        fun attack(attack: PoisonedStoryAttack): Attack
    }
}
