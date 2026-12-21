package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.model.DataError

/** User-facing words for a [DataError]. An exhaustive `when`: a new error case must be given a message to compile. */
@Composable
internal fun DataError.userMessage(): String =
    when (this) {
        DataError.Network.NoConnection -> stringResource(R.string.error_offline)
        DataError.Network.Timeout -> stringResource(R.string.error_timeout)
        is DataError.Network.Server -> stringResource(R.string.error_server, code)
        DataError.Network.Unauthorized -> stringResource(R.string.error_unauthorized)
        DataError.Network.Unknown -> stringResource(R.string.error_generic)
        DataError.NotFound -> stringResource(R.string.error_not_found)
        is DataError.Validation -> stringResource(R.string.error_generic)
    }

internal fun DataError.isOffline(): Boolean = this == DataError.Network.NoConnection || this == DataError.Network.Timeout
