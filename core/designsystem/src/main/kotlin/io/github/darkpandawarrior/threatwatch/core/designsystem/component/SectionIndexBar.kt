package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

/**
 * A jump list for one screen: a [SectionChipRow] whose chips scroll to a section instead of filtering.
 * [currentKey] is the section now at the top; the row marks it and keeps it in view. The caller does the
 * scrolling in [onJump] and reports back which section is current.
 */
@Composable
fun SectionIndexBar(
    sections: List<ChipOption>,
    currentKey: String?,
    onJump: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionChipRow(sections, currentKey, onJump, modifier, onClickLabel = stringResource(R.string.ds_jump_to_section))
}
