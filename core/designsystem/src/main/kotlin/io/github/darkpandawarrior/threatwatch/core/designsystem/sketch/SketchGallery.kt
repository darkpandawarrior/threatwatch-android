package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.rememberHeartbeat
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

private class GalleryEntry(
    val name: String,
    val mini: Boolean = false,
    val content: @Composable (Modifier) -> Unit,
)

private val entries =
    listOf(
        GalleryEntry("SentinelPatrol") { SentinelPatrol(it) },
        GalleryEntry("SentinelHero (feed masthead, reacts)") { ReactingHero(it) },
        GalleryEntry("DetectiveSearch") { DetectiveSearch(it) },
        GalleryEntry("GuardAsleep") { GuardAsleep(it) },
        GalleryEntry("GuardAsleep (mini)", mini = true) { GuardAsleep(it, compact = true) },
        GalleryEntry("GuardWakes") { GuardWakes(it) },
        GalleryEntry("GuardWakes (mini)", mini = true) { GuardWakes(it, compact = true) },
        GalleryEntry("ShieldDeflect") { ShieldDeflect(it) },
        GalleryEntry("ShieldDeflect (mini)", mini = true) { ShieldDeflect(it, compact = true) },
        GalleryEntry("OfflineUmbrella") { OfflineUmbrella(it) },
        GalleryEntry("OfflineUmbrella (mini)", mini = true) { OfflineUmbrella(it, compact = true) },
        GalleryEntry("WireFixer") { WireFixer(it) },
        GalleryEntry("AlarmBell") { AlarmBell(it) },
        GalleryEntry("AllClearWave") { AllClearWave(it) },
        GalleryEntry("SweepToBin") { SweepToBin(it) },
        GalleryEntry("SweepToBin (mini)", mini = true) { SweepToBin(it, compact = true) },
        GalleryEntry("ChaosMonkey") { ChaosMonkey(it) },
        GalleryEntry("ShushCamera") { ShushCamera(it) },
        GalleryEntry("ShushCamera (mini)", mini = true) { ShushCamera(it, compact = true) },
        GalleryEntry("BugHunt") { BugHunt(it) },
        GalleryEntry("ShieldDrawOn") { ShieldDrawOn(it) },
        GalleryEntry("OnboardWatch") { OnboardWatch(it) },
        GalleryEntry("OnboardSubscribe") { OnboardSubscribe(it) },
        GalleryEntry("OnboardNotify") { OnboardNotify(it) },
    )

@Composable
private fun ReactingHero(modifier: Modifier) {
    var key by remember { mutableIntStateOf(0) }
    val beat = rememberHeartbeat()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SentinelHero(beat, DpOffset(28.dp, 28.dp), Modifier.fillMaxWidth().height(HERO_PREVIEW_HEIGHT), key)
        OutlinedButton(onClick = { key++ }) { Text(stringResource(R.string.sketch_gallery_react)) }
    }
}

private val HERO_PREVIEW_HEIGHT = 200.dp

/**
 * Every sketch scene on one scrollable page, with a boil switch and a roughness slider. Meant for the
 * debug tab. Scenes scrolled off screen leave composition, so only the visible ones tick.
 */
@Composable
fun SketchGallery(modifier: Modifier = Modifier) {
    var boil by remember { mutableStateOf(true) }
    var roughness by remember { mutableFloatStateOf(1f) }
    val style = remember(boil, roughness) { SketchStyle(roughness = roughness, boil = boil) }
    CompositionLocalProvider(LocalSketchStyle provides style) {
        Surface(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.sketch_gallery_title), style = MaterialTheme.typography.headlineSmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.sketch_gallery_boil), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = boil, onCheckedChange = { boil = it })
                        }
                        Text(stringResource(R.string.sketch_gallery_roughness, "%.1f".format(roughness)), style = MaterialTheme.typography.bodyMedium)
                        Slider(value = roughness, onValueChange = { roughness = it }, valueRange = 0f..3f)
                    }
                }
                items(entries, key = { it.name }) { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(entry.name, style = MaterialTheme.typography.labelLarge)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            entry.content(if (entry.mini) Modifier.padding(8.dp) else Modifier.fillMaxWidth().padding(8.dp))
                        }
                    }
                }
            }
        }
    }
}
