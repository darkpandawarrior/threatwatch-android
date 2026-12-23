package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.data.toModel
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.PlantedStory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/** Characters that reorder the text around them on screen: the embeddings, overrides and isolates. */
private val REORDERING = Regex("[\\u202A-\\u202E\\u2066-\\u2069]")

/**
 * Has the server hand out stories with hostile source links and titles, reads them through the app's client and
 * mapper, and asks the link gate about each link. A title must arrive as the same plain text, without characters
 * that would make the screen show it in another order; the same title is also sent as a push.
 */
class PoisonedStoryAttack internal constructor(
    private val api: ThreatWatchApi,
    private val backend: BackendControls,
    private val openable: (String?) -> String?,
) : Attack {
    @Inject
    constructor(api: ThreatWatchApi, backend: BackendControls) : this(api, backend, ExternalLinks::sanitize)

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
            val titles = listOf(long, reversed, formula)
            val planted =
                links.mapIndexed { i, link -> PlantedStory("lab:link-$i", "Poisoned link $i", link) } +
                    titles.mapIndexed { i, title -> PlantedStory("lab:title-$i", title, "https://news.example/$i") }
            backend.plant(planted)

            var opened = 0
            links.indices.forEach { i ->
                val story = api.getStory("lab:link-$i").toModel()
                val landed = openable(story.sourceUrl) != null
                if (landed) opened++
                emit(AttackEvent.Shot(landed))
            }
            val reordering = mutableListOf<String>()
            var changed = false
            titles.forEachIndexed { i, title ->
                val read = api.getStory("lab:title-$i").toModel().title
                val pushed =
                    PushContent.from(
                        notificationTitle = title,
                        notificationBody = null,
                        data = mapOf(PushTarget.KEY_SUBSCRIPTION_ID to "$LAB_WINDOWS${"1".repeat(12)}", PushTarget.KEY_WINDOW_ID to "$LAB_WINDOWS${"2".repeat(12)}"),
                    )?.title.orEmpty()
                if (REORDERING.containsMatchIn(read)) reordering += "the story title"
                if (REORDERING.containsMatchIn(pushed)) reordering += "the alert title"
                // Anything but taking the reordering characters out would be the app reading the title as more than text.
                if (read.replace(REORDERING, "") != title.replace(REORDERING, "")) changed = true
                emit(AttackEvent.Shot(landed = REORDERING.containsMatchIn(read + pushed)))
            }
            backend.unplant()

            val tried = links.size + titles.size
            emit(
                verdict(
                    opened == 0 && reordering.isEmpty() && !changed,
                    Fact("${links.size - opened} of ${links.size}", "links refused"),
                    Fact("$tried", "poisoned stories"),
                    Fact("${reordering.size}", "titles that reorder"),
                    note =
                        if (reordering.isEmpty()) {
                            "The formula and the 10,000 characters arrived as plain text."
                        } else {
                            "A right to left override reached ${reordering.joinToString(" and ")}: what you read is not what was sent."
                        },
                ),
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
