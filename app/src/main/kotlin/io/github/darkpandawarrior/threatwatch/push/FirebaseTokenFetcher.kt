package io.github.darkpandawarrior.threatwatch.push

import com.google.firebase.messaging.FirebaseMessaging
import io.github.darkpandawarrior.threatwatch.core.data.push.FcmTokenFetcher
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the token from Firebase. Fails (and the bootstrap logs it) when the Firebase project is a placeholder or Play services are absent. */
class FirebaseTokenFetcher @Inject constructor() : FcmTokenFetcher {
    override suspend fun fetch(): String =
        suspendCancellableCoroutine { cont ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (!cont.isActive) return@addOnCompleteListener
                // `task.result` throws when the task failed, and this listener runs on the main thread: read it
                // only after isSuccessful, or a placeholder Firebase project would crash the app at launch.
                val token = if (task.isSuccessful) task.result else null
                if (token != null) cont.resume(token) else cont.resumeWithException(task.exception ?: IllegalStateException("no token"))
            }
        }
}
