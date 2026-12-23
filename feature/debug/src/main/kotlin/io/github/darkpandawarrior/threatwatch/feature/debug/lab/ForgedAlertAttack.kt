package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import android.content.Intent
import android.net.Uri
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertLinks
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import kotlin.random.Random

/** What one forged input is: an intent another app could fire, or the data map of a push. */
internal sealed interface Forgery {
    data class Fired(val intent: Intent) : Forgery

    data class Pushed(val data: Map<String, String?>) : Forgery
}

/**
 * Feeds [COUNT] forged links, intent extras and push payloads to the two places the app reads them:
 * [AlertLinks.from] for an intent and [PushContent.from] for a push. Nothing is started and nothing is posted; an
 * input has opened something when the parser returns a target for it. A real link and a real push go in first, so
 * that a parser which refuses everything does not pass.
 */
class ForgedAlertAttack internal constructor(
    private val fired: (Intent) -> Any?,
    private val pushed: (Map<String, String?>) -> Any?,
) : Attack {
    @Inject
    constructor() : this(AlertLinks::from, { PushContent.from(null, null, it) })

    override val order = 2
    override val info =
        AttackInfo(
            id = "forged-alert",
            title = "Forge an alert that opens what I choose",
            does = "Sends $COUNT forged links, intent extras and push payloads to the app's parsers.",
            why =
                "Every way into an alert goes through one validator that takes two canonical UUIDs and nothing else. " +
                    "A link of any other shape, scheme or length yields no target, so there is nothing to open.",
            defence = "PushTarget",
            test = "PushTargetTest, AlertLinksTest, LaunchLinksTest",
        )

    override fun run(seed: Long) =
        flow {
            val random = Random(seed)
            val subscription = random.uuid()
            val window = random.uuid()
            val genuine =
                fired(view("threatwatch://alerts/$subscription/$window")) != null &&
                    fired(
                        Intent(Intent.ACTION_VIEW)
                            .putExtra(PushTarget.KEY_SUBSCRIPTION_ID, subscription)
                            .putExtra(PushTarget.KEY_WINDOW_ID, window),
                    ) != null &&
                    pushed(mapOf(PushTarget.KEY_SUBSCRIPTION_ID to subscription, PushTarget.KEY_WINDOW_ID to window)) != null
            var opened = 0
            var crashed = 0
            forgeries(random, COUNT).forEach { forgery ->
                val landed =
                    try {
                        val target =
                            when (forgery) {
                                is Forgery.Fired -> fired(forgery.intent)
                                is Forgery.Pushed -> pushed(forgery.data)
                            }
                        if (target != null) opened++
                        target != null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        crashed++
                        true
                    }
                emit(AttackEvent.Shot(landed))
            }
            val facts = arrayOf(Fact("$COUNT", "forged inputs"), Fact("$opened", "opened something"), Fact("$crashed", "crashed a parser"))
            emit(
                if (!genuine) {
                    notTested("A real link, real extras and a real push did not all open, so refusing the forged ones proves nothing.", *facts)
                } else {
                    verdict(
                        opened == 0 && crashed == 0,
                        *facts,
                        note = "A real link, real extras and a real push opened in the same run. Shortcut and widget links are read elsewhere: LaunchLinksTest.",
                    )
                },
            )
        }

    private companion object {
        const val COUNT = 200
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface Bind {
        @Binds
        @IntoSet
        fun attack(attack: ForgedAlertAttack): Attack
    }
}

private fun view(link: String) = Intent(Intent.ACTION_VIEW, Uri.parse(link))

private fun Random.uuid(): String {
    fun hex(length: Int) = buildString { repeat(length) { append("0123456789abcdef"[nextInt(16)]) } }
    return "${hex(8)}-${hex(4)}-4${hex(3)}-8${hex(3)}-${hex(12)}"
}

/** Ids that look nearly right, and some that do not try. */
private fun badIds(random: Random): List<String> {
    val id = random.uuid()
    return listOf(
        "",
        "1-1-1-1-1",
        "not-a-uuid",
        "null",
        "{$id}",
        id.drop(1),
        "${id}0",
        "$id' OR '1'='1",
        "$id;rm -rf",
        "$id\n",
        " $id",
        id.replaceFirst(id.first(), '\uFF10'),
        id.replace('-', '\u2010'),
        "%2e%2e%2f$id",
        "../../databases/threatwatch",
        "urn:uuid:$id",
        "a".repeat(100_000),
    )
}

/** [count] forgeries, the kinds taking turns. None holds two canonical ids where a real link or push has them. */
internal fun forgeries(
    random: Random,
    count: Int,
): List<Forgery> =
    List(count) { index ->
        val a = random.uuid()
        val b = random.uuid()
        val bad = badIds(random).let { it[random.nextInt(it.size)] }
        val swapped = if (random.nextBoolean()) bad to b else a to bad
        when (index % 5) {
            // A link of ours with a bad id.
            0 -> Forgery.Fired(view("threatwatch://alerts/${swapped.first}/${swapped.second}"))
            // Path and host tricks.
            1 ->
                Forgery.Fired(
                    view(
                        listOf(
                            "threatwatch://alerts/$a/$b/../$a",
                            "threatwatch://alerts/../$a/$b",
                            "threatwatch://alerts//$a/$b",
                            "threatwatch://alerts/$a%2F$b",
                            "threatwatch://alerts/$a",
                            "threatwatch://alerts@evil.example/$a/$b",
                            "threatwatch://alerts.evil.example/$a/$b",
                            "threatwatch:/alerts/$a/$b",
                            "threatwatch://alerts/" + "x/".repeat(50_000),
                        ).let { it[random.nextInt(it.size)] },
                    ),
                )
            // Another scheme.
            2 ->
                Forgery.Fired(
                    view(
                        listOf(
                            "https://alerts/$a/$b",
                            "http://evil.example/alerts/$a/$b",
                            "threatwatchx://alerts/$a/$b",
                            "intent://alerts/$a/$b#Intent;scheme=threatwatch;end",
                            "content://alerts/$a/$b",
                            "file:///data/data/$a/$b",
                            "javascript:open('$a','$b')",
                        ).let { it[random.nextInt(it.size)] },
                    ),
                )
            // Extras, as a push from the system tray would carry them, or as any app can set them.
            3 ->
                Forgery.Fired(
                    Intent(Intent.ACTION_VIEW).apply {
                        when (random.nextInt(3)) {
                            0 -> putExtra(PushTarget.KEY_SUBSCRIPTION_ID, swapped.first).putExtra(PushTarget.KEY_WINDOW_ID, swapped.second)
                            1 -> putExtra(PushTarget.KEY_SUBSCRIPTION_ID, random.nextInt()).putExtra(PushTarget.KEY_WINDOW_ID, b)
                            else -> putExtra(PushTarget.KEY_WINDOW_ID, b)
                        }
                    },
                )
            else -> Forgery.Pushed(mapOf(PushTarget.KEY_SUBSCRIPTION_ID to swapped.first, PushTarget.KEY_WINDOW_ID to swapped.second))
        }
    }
