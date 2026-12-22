/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Adapted from androidx-material3-samples/.../samples/ButtonGroupSamples.kt (`SingleSelectConnectedButtonGroupSample`),
// changes: generic over the option type, labels supplied by the caller, 48dp minimum height, radio-button semantics,
// and wrapping at large font sizes.

package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One row of connected toggle buttons where exactly one option is selected. At large font sizes they wrap. */
@Composable
fun <T> ConnectedChoice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Equal widths cannot hold the labels once text is much larger: then each button takes what it needs.
    val large = LocalDensity.current.fontScale > LARGE_FONT_SCALE
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { if (it) onSelect(option) },
                shapes =
                    when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                // A short label such as "3" must still be wide enough to hit.
                modifier =
                    (if (large) Modifier.widthIn(min = 48.dp) else Modifier.weight(1f))
                        .heightIn(min = 48.dp)
                        .semantics { role = Role.RadioButton },
                // The default 24dp side padding leaves "Timeout" and "Offline" no room in a four-way row.
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(label(option), maxLines = 1, style = MaterialTheme.typography.labelMedium, softWrap = false)
            }
        }
    }
}

private const val LARGE_FONT_SCALE = 1.3f
