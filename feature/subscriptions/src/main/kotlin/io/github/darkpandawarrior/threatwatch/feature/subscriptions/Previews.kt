package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.flow.flowOf
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId

private val NOW: Instant = Instant.parse("2026-12-22T09:00:00Z")

private fun sampleSubscription(
    cadence: Cadence = Cadence.Weekly(LocalTime.of(9, 0), DayOfWeek.MONDAY),
    paused: Boolean = false,
) = Subscription(
    id = "s1",
    name = "Qilin and ransomware in healthcare",
    filters =
        SubscriptionFilters()
            .with(FilterField.Categories, listOf("ransomware_activity"))
            .with(FilterField.Actors, listOf("Qilin", "Akira", "Play"))
            .with(FilterField.TargetSectors, listOf("Healthcare")),
    cadence = cadence,
    timezone = ZoneId.of("Asia/Kolkata"),
    nextFireAt = NOW.plusSeconds(3 * 3600 + 12 * 60),
    isPaused = paused,
    createdAt = NOW,
    updatedAt = NOW,
)

@Composable
private fun Host(
    dark: Boolean = true,
    content: @Composable () -> Unit,
) {
    ThreatWatchTheme(darkTheme = dark) {
        Surface { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } }
    }
}

@Composable
private fun Row(
    subscription: Subscription,
    pause: PauseUiState? = null,
) = SubscriptionRow(subscription, pause, NOW, shakes = 0, onClick = {}, onPausedChange = {}, onDelete = {})

@Preview(name = "Row: normal, paused, realtime, syncing", showBackground = true, widthDp = 380)
@Composable
private fun SubscriptionRowPreview() =
    Host {
        Row(sampleSubscription())
        Row(sampleSubscription(paused = true))
        Row(sampleSubscription(cadence = Cadence.Realtime).copy(nextFireAt = null))
        Row(sampleSubscription(), PauseUiState(desired = true, confirmed = false, syncing = true))
    }

@Preview(name = "Row: light", showBackground = true, widthDp = 380)
@Composable
private fun SubscriptionRowLightPreview() = Host(dark = false) { Row(sampleSubscription()) }

private fun draft(
    kind: CadenceKind,
    block: SubscriptionDraft.() -> SubscriptionDraft = { this },
) = SubscriptionDraft(name = "x", cadenceKind = kind).block()

@Preview(name = "Editor cadence: weekly", showBackground = true, widthDp = 380)
@Composable
private fun CadenceWeeklyPreview() =
    Host { CadenceEditor(draft(CadenceKind.Weekly) { copy(time = LocalTime.of(9, 0), dayOfWeek = DayOfWeek.WEDNESDAY) }, noActions()) }

@Preview(name = "Editor cadence: monthly", showBackground = true, widthDp = 380)
@Composable
private fun CadenceMonthlyPreview() =
    Host { CadenceEditor(draft(CadenceKind.Monthly) { copy(time = LocalTime.of(18, 30), dayOfMonth = 14) }, noActions()) }

@Preview(name = "Editor cadence: yearly", showBackground = true, widthDp = 380)
@Composable
private fun CadenceYearlyPreview() =
    Host { CadenceEditor(draft(CadenceKind.Yearly) { copy(time = LocalTime.of(7, 0), dayOfMonth = 1, month = Month.MARCH) }, noActions()) }

@Preview(name = "Editor cadence: hourly and realtime", showBackground = true, widthDp = 380)
@Composable
private fun CadenceHourlyPreview() =
    Host {
        CadenceEditor(draft(CadenceKind.Hourly) { copy(minute = 15) }, noActions())
        CadenceEditor(draft(CadenceKind.Realtime), noActions())
    }

private fun noActions() = CadenceActions({}, {}, {}, {}, {}, {})

private val matches =
    listOf(
        StoryCard("k1", "Qilin hits a hospital network with a new loader", "Glance", NOW.minusSeconds(3_600), "Ransomware", 4),
        StoryCard("k2", "Akira affiliates shift to VPN appliance exploits", "Glance", NOW.minusSeconds(86_400), "Threat Actors", 6),
    )

@Composable
private fun DetailPreview(
    matchesLoad: MatchesLoad,
    items: List<StoryCard>,
) {
    val paging = remember(items) { flowOf(PagingData.from(items)) }.collectAsLazyPagingItems()
    Host {
        SubscriptionDetailScreen(
            state = DetailState.Content(sampleSubscription(), matchesLoad),
            pause = null,
            now = NOW,
            matches = paging,
            onBack = {},
            onEdit = {},
            onPausedChange = {},
            onRetry = {},
            onRetryMatches = {},
            onOpenStory = {},
        )
    }
}

@Preview(name = "Detail: loaded", showBackground = true, widthDp = 380, heightDp = 700)
@Composable
private fun DetailLoadedPreview() = DetailPreview(MatchesLoad.Loaded, matches)

@Preview(name = "Detail: matches failed, subscription shown", showBackground = true, widthDp = 380, heightDp = 700)
@Composable
private fun DetailMatchesFailedPreview() = DetailPreview(MatchesLoad.Failed(DataError.Network.Timeout), emptyList())

@Preview(name = "Detail: no matches yet", showBackground = true, widthDp = 380, heightDp = 700)
@Composable
private fun DetailMatchesEmptyPreview() = DetailPreview(MatchesLoad.Empty, emptyList())

@Preview(name = "Detail: matches loading", showBackground = true, widthDp = 380, heightDp = 700)
@Composable
private fun DetailMatchesLoadingPreview() = DetailPreview(MatchesLoad.Loading, emptyList())

@Preview(name = "Detail: subscription failed", showBackground = true, widthDp = 380, heightDp = 700)
@Composable
private fun DetailSubscriptionFailedPreview() {
    val paging = remember { flowOf(PagingData.from(emptyList<StoryCard>())) }.collectAsLazyPagingItems()
    Host {
        SubscriptionDetailScreen(
            state = DetailState.Error(DataError.Network.Server(503)),
            pause = null,
            now = NOW,
            matches = paging,
            onBack = {},
            onEdit = {},
            onPausedChange = {},
            onRetry = {},
            onRetryMatches = {},
            onOpenStory = {},
        )
    }
}
