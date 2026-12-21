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
                val token = task.result
                if (task.isSuccessful && token != null) cont.resume(token) else cont.resumeWithException(task.exception ?: IllegalStateException("no token"))
            }
        }
}
