package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.WireFixer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Reusable primitives adapted from the toolkit's designsystem `Primitives.kt`; string defaults come from resources.

/**
 * Bordered surface card — the fundamental container: optional leading icon in a tinted rounded
 * container, title + subtitle, and a trailing action slot, with the body rendered below in a
 * Column.
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    contentPadding: androidx.compose.ui.unit.Dp = DesignTokens.Spacing.l,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .clip(DesignTokens.Shape.card)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, DesignTokens.Shape.card)
                .padding(contentPadding),
    ) {
        val hasHeader = title != null || subtitle != null || leadingIcon != null || trailingAction != null
        if (hasHeader) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = DesignTokens.Spacing.m),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
                ) {
                    if (leadingIcon != null) {
                        Box(
                            Modifier
                                .clip(
                                    DesignTokens.Shape.chip,
                                ).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(9.dp),
                        ) {
                            Icon(
                                leadingIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(DesignTokens.Size.icon),
                            )
                        }
                    }
                    Column {
                        if (title != null) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
                if (trailingAction != null) Box(Modifier.padding(start = DesignTokens.Spacing.s)) { trailingAction() }
            }
        }
        content()
    }
}

/** Section label — the "// SECTION" mono caption idiom above grouped content. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier.padding(vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(DesignTokens.Size.iconInline),
            )
        }
        Text(
            text.uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Small pill / tag chip. */
@Composable
fun TagChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val pill = Modifier.clip(DesignTokens.Shape.chip).background(bg).padding(horizontal = 10.dp, vertical = 5.dp)
    if (onClick == null) {
        Box(modifier.then(pill)) { Text(text, style = MaterialTheme.typography.labelSmall, color = fg) }
    } else {
        // Clickable chips get a 48dp touch box (DESIGN.md minTouch) around the unchanged pill.
        Box(
            modifier
                .minimumInteractiveComponentSize().clickable(role = Role.Button, onClick = onClick)
                .semantics { this.selected = selected },
            contentAlignment = Alignment.Center,
        ) {
            Box(pill) { Text(text, style = MaterialTheme.typography.labelSmall, color = fg) }
        }
    }
}

/**
 * The failed state. Retry is optional — a permanently failed screen (404, revoked
 * access) should not offer a button that will fail again.
 *
 * Colours come from `MaterialTheme.colorScheme.error`, never a literal.
 */
@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = stringResource(R.string.ds_retry),
    illustration: (@Composable () -> Unit)? = DefaultErrorIllustration,
) {
    // Every error in the app shares this one slot, so a screen gets the sketch for free. It is dropped in a short
    // container (a card, a sheet) where it would push the message and the button off screen.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val room = illustration != null && maxHeight >= ILLUSTRATION_MIN_HEIGHT
        Column(
            modifier = Modifier.fillMaxSize().padding(DesignTokens.Spacing.huge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (room) {
                illustration?.invoke()
                Spacer(Modifier.height(DesignTokens.Spacing.m))
            }
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Spacer(Modifier.height(DesignTokens.Spacing.xs))
            }
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (title == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
            if (onRetry != null) {
                Spacer(Modifier.height(DesignTokens.Spacing.l))
                Button(onClick = onRetry) { Text(retryLabel) }
            }
        }
    }
}

private val ILLUSTRATION_MIN_HEIGHT = 300.dp

/** The wire-fixer sketch, the default picture for any error. */
val DefaultErrorIllustration: @Composable () -> Unit = { WireFixer(Modifier.widthIn(max = 320.dp)) }

/**
 * The succeeded-but-nothing-here state. Distinct from [ErrorState] on purpose:
 * "no search results" is a normal outcome and must not be painted in the error colour.
 */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    icon: ImageVector? = null,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    illustration: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(DesignTokens.Spacing.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (illustration != null) {
            illustration()
            Spacer(Modifier.height(DesignTokens.Spacing.m))
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(DesignTokens.Size.iconXl),
            )
            Spacer(Modifier.height(DesignTokens.Spacing.m))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Spacer(Modifier.height(DesignTokens.Spacing.xs))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (ctaLabel != null && onCta != null) {
            Spacer(Modifier.height(DesignTokens.Spacing.l))
            FilledTonalButton(onClick = onCta) { Text(ctaLabel) }
        }
        if (action != null) {
            Spacer(Modifier.height(DesignTokens.Spacing.l))
            action()
        }
    }
}

private val EyebrowStyle: TextStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 2.sp,
    )
