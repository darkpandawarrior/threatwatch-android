package io.github.darkpandawarrior.threatwatch.core.designsystem

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipCascade
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCardSkeleton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.AnimatedCounter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MorphingFab
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.PulseDot
import io.github.darkpandawarrior.threatwatch.core.model.Tlp

/** Wraps a preview in the app theme, optionally with reduced motion forced on. */
@Composable
private fun PreviewHost(
    dark: Boolean,
    reduced: Boolean = false,
    content: @Composable () -> Unit,
) {
    ThreatWatchTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalReducedMotion provides reduced) {
            Surface { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } }
        }
    }
}

@Composable
private fun Gallery() {
    var selected by remember { mutableStateOf<String?>(null) }
    StoryCard(
        activityKey = "k1",
        title = "Qilin affiliates pivot to ESXi with a signed driver",
        atAGlance = "Operators are disabling EDR through a vulnerable signed driver before encrypting hypervisors.",
        sectionLabel = "Ransomware",
        publishedLabel = "2h ago",
        readTimeMinutes = 3,
        onClick = {},
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Tlp.Clear, Tlp.Green, Tlp.Amber, Tlp.AmberStrict, Tlp.Red).forEach { TlpBadge(it, glow = it == Tlp.Red) }
    }
    SectionChipRow(
        options = listOf(ChipOption(null, "All"), ChipOption("ransomware", "Ransomware"), ChipOption("vulns", "Vulnerabilities")),
        selectedKey = selected,
        onSelect = { selected = it },
    )
    ChipCascade("Actors", listOf("Qilin", "Scattered Spider", "APT29"))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        AnimatedCounter(1284, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
        PulseDot()
        StatusPill("Live", StatusTone.Success)
        MorphingFab(visible = true, onClick = {}, icon = Icons.Filled.KeyboardArrowUp, contentDescription = "Top")
    }
}

@Preview(name = "gallery dark", widthDp = 380, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GalleryDarkPreview() = PreviewHost(dark = true) { Gallery() }

@Preview(name = "gallery light", widthDp = 380, heightDp = 760)
@Composable
private fun GalleryLightPreview() = PreviewHost(dark = false) { Gallery() }

@Preview(name = "gallery reduced motion", widthDp = 380, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GalleryReducedPreview() = PreviewHost(dark = true, reduced = true) { Gallery() }

@Preview(name = "states", widthDp = 380, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatesPreview() =
    PreviewHost(dark = true) {
        StoryCardSkeleton()
        EmptyState(
            title = "No results for \"qilin\"",
            body = "Try a shorter search or clear the filters.",
            icon = Icons.Filled.Search,
            ctaLabel = "Clear search",
            onCta = {},
            modifier = Modifier.height(260.dp),
        )
        ErrorState("Couldn't reach the server.", Modifier.height(220.dp).fillMaxWidth(), onRetry = {})
    }
