package io.github.darkpandawarrior.threatwatch.ask

import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.map.cveIn
import io.github.darkpandawarrior.threatwatch.core.domain.map.searchCommands

/** A main screen or page the sheet can go to. */
internal enum class AskPlace(
    val title: Int,
) {
    Now(R.string.nav_feed),
    Map(R.string.nav_radar),
    Watches(R.string.nav_subscriptions),
    Lab(R.string.nav_debug),
    NewSubscription(R.string.ask_new_subscription),
    Settings(R.string.ask_settings),
}

/** What the app's side of the sheet does; the host navigates, the ViewModel sends. */
internal class AskMoves(
    val goTo: (AskPlace) -> Unit,
    val openWatch: (id: String) -> Unit,
    val setPaused: (id: String, name: String, paused: Boolean) -> Unit,
    val openName: (EntityField, String) -> Unit,
    val understand: (words: String) -> Unit,
    val search: (words: String) -> Unit,
    val openStory: (StoryCard) -> Unit,
)

/**
 * The rows for [words]: a whole CVE id, then what the screen offers, screens, watches and names that hold every
 * word, best first, then the words themselves, to be read as filters or searched as they are, and last the pauses
 * and resumes. The stories that hold the words come in under the text search as they are typed, and only [matches] for
 * exactly these words are shown. Enter runs the first row, so it never changes a watch, and words that name nothing go to the engine.
 */
@Composable
internal fun askRows(
    words: String,
    offered: List<AskCommand>,
    places: List<AskPlace>,
    watches: List<AskWatch>,
    names: List<AskName>,
    moves: AskMoves,
    matches: AskMatches? = null,
): List<AskCommand> {
    val res = LocalResources.current
    val go = res.getString(R.string.ask_kind_go)
    val watch = res.getString(R.string.ask_kind_watch)
    val all = offered.toMutableList()
    places.forEach { place -> all += AskCommand(res.getString(place.title), go) { moves.goTo(place) } }
    val changes = mutableListOf<AskCommand>()
    watches.forEach { held ->
        val pause = if (held.paused) R.string.ask_resume else R.string.ask_pause
        all += AskCommand(res.getString(R.string.ask_open, held.name), watch) { moves.openWatch(held.id) }
        changes += AskCommand(res.getString(pause, held.name), watch) { moves.setPaused(held.id, held.name, !held.paused) }
    }
    names.forEach { named ->
        val kind =
            res.getString(
                when (named.field) {
                    EntityField.Actor -> R.string.ask_kind_actor
                    EntityField.Malware -> R.string.ask_kind_malware
                    else -> R.string.ask_kind_cve
                },
            )
        val counted = res.getQuantityString(R.plurals.ask_stories, named.stories, named.stories)
        all += AskCommand(named.name, "$kind, $counted") { moves.openName(named.field, named.name) }
    }

    val typed = words.trim()
    fun matching(rows: List<AskCommand>) = searchCommands(rows, typed) { "${it.title} ${it.kind}" }
    if (typed.isEmpty()) return all + changes
    val found = matching(all)
    val cve = cveIn(typed)?.takeIf { id -> all.none { it.title.equals(id, ignoreCase = true) } }
    val cveRow = cve?.let { id -> AskCommand(res.getString(R.string.ask_cve, id), res.getString(R.string.ask_kind_cve)) { moves.openName(EntityField.Cve, id) } }
    val answer = matches?.takeIf { it.words == typed }
    val said =
        when {
            answer == null -> res.getString(R.string.ask_search_kind)
            answer.count == null -> res.getString(R.string.ask_search_failed)
            answer.count == 0 -> res.getString(R.string.ask_search_none)
            else -> res.getQuantityString(R.plurals.ask_stories, answer.count, answer.count)
        }
    return listOfNotNull(cveRow) + found +
        AskCommand(res.getString(R.string.ask_understand, typed), res.getString(R.string.ask_understand_kind)) { moves.understand(typed) } +
        AskCommand(res.getString(R.string.ask_search, typed), res.getString(R.string.ask_search_kind), said) { moves.search(typed) } +
        answer?.stories.orEmpty().map { story -> AskCommand(story.title, res.getString(R.string.ask_kind_story, story.sectionLabel)) { moves.openStory(story) } } +
        matching(changes)
}

/** The feed filters for one name. Only a CVE has no filter of its own in a subscription and goes in its own slot. */
internal fun valueFilters(
    field: EntityField,
    name: String,
): FeedFilters =
    field.filter?.let { FeedFilters(entities = SubscriptionFilters().with(it, listOf(name))) }
        ?: FeedFilters(cves = listOf(name))
