package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens

/** One of the app's sections, as the bottom bar and the side rail list it. */
data class NavSection(
    val label: String,
    val icon: ImageVector,
)

/** The sections along the bottom. The one in view has its icon and its name in one colour. */
@Composable
fun SectionsBar(
    sections: List<NavSection>,
    isSelected: (Int) -> Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val teal = MaterialTheme.colorScheme.primary
    NavigationBar(modifier) {
        sections.forEachIndexed { i, section ->
            NavigationBarItem(
                selected = isSelected(i),
                onClick = { onSelect(i) },
                icon = { Icon(section.icon, contentDescription = null) },
                label = { SectionName(section.label) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = teal, selectedTextColor = teal),
            )
        }
    }
}

/** The sections down the side. */
@Composable
fun SectionsRail(
    sections: List<NavSection>,
    isSelected: (Int) -> Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val teal = MaterialTheme.colorScheme.primary
    NavigationRail(modifier) {
        sections.forEachIndexed { i, section ->
            NavigationRailItem(
                selected = isSelected(i),
                onClick = { onSelect(i) },
                icon = { Icon(section.icon, contentDescription = null) },
                // A rail is as wide as its widest name, so the names have a limit: the screen beside it needs the room.
                label = { SectionName(section.label, Modifier.widthIn(max = RAIL_NAME_MAX)) },
                colors = NavigationRailItemDefaults.colors(selectedIconColor = teal, selectedTextColor = teal),
            )
        }
    }
}

/** A section's name under its icon: on one line, made smaller when it does not fit rather than broken in two. */
@Composable
private fun SectionName(
    name: String,
    modifier: Modifier = Modifier,
) {
    Text(
        name,
        modifier.padding(horizontal = DesignTokens.Spacing.xs),
        // The width is fixed, so spacing that grows with the text size only takes letters' room.
        letterSpacing = 0.sp,
        maxLines = 1,
        // The size is stepped down until this no longer applies. Clipped, a broken word's lost half counted as fitting.
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = NAME_MIN_SIZE, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
    )
}

private val NAME_MIN_SIZE = 4.sp
private val RAIL_NAME_MAX = 96.dp
