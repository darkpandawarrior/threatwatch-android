package io.github.darkpandawarrior.threatwatch.core.data.live

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map

/** True while any screen of the app is showing. A rotation does not count as leaving. */
internal fun appOnScreen(): Flow<Boolean> =
    ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) }

/** True while the phone has a default network. */
internal fun Context.online(): Flow<Boolean> =
    callbackFlow {
        val manager = getSystemService(ConnectivityManager::class.java)
        trySend(manager.activeNetwork != null)
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(true)
                }

                override fun onLost(network: Network) {
                    trySend(false)
                }
            }
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate()
