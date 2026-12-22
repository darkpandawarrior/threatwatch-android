package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing

/**
 * Marks the text of a restricted report as sensitive. From Android 14 only services that declare themselves
 * accessibility tools, as TalkBack does, can then read it. Older versions have no such filter and behave as
 * before. An unknown marking (`null` while loading) counts as restricted.
 */
fun Modifier.sensitiveStoryText(tlp: Tlp?): Modifier =
    if (tlpSharing(tlp) == TlpSharing.Open) this else semantics { isSensitiveData = true }
