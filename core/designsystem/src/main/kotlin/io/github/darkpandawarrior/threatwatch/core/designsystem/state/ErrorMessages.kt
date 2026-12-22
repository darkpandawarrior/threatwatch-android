package io.github.darkpandawarrior.threatwatch.core.designsystem.state

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.model.DataError

/** User-facing words for a [DataError]. An exhaustive `when`: a new error case must be given a message to compile. */
@Composable
fun DataError.userMessage(): String =
    when (this) {
        DataError.Network.NoConnection -> stringResource(R.string.ds_error_offline)
        DataError.Network.Timeout -> stringResource(R.string.ds_error_timeout)
        is DataError.Network.Server -> stringResource(R.string.ds_error_server, code)
        DataError.Network.Unauthorized -> stringResource(R.string.ds_error_unauthorized)
        DataError.Network.Unknown -> stringResource(R.string.ds_error_generic)
        DataError.NotFound -> stringResource(R.string.ds_error_not_found)
        is DataError.Validation -> stringResource(R.string.ds_error_generic)
    }

/** A timeout is not offline: the request went out and the server was slow, which has its own message. */
fun DataError.isOffline(): Boolean = this == DataError.Network.NoConnection
