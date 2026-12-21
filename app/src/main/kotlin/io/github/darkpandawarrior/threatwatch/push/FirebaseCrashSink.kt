package io.github.darkpandawarrior.threatwatch.push

import com.google.firebase.crashlytics.FirebaseCrashlytics
import io.github.darkpandawarrior.threatwatch.core.data.CrashSink
import javax.inject.Inject
import javax.inject.Singleton

/** Crashlytics. Every call is wrapped by `AllowListedErrorReporter`, so a missing Firebase app cannot crash the caller. */
@Singleton
class FirebaseCrashSink @Inject constructor() : CrashSink {
    private val crashlytics get() = FirebaseCrashlytics.getInstance()

    override fun setCustomKey(key: String, value: String) = crashlytics.setCustomKey(key, value)

    override fun setUserId(id: String) = crashlytics.setUserId(id)

    override fun log(message: String) = crashlytics.log(message)

    override fun recordException(throwable: Throwable) = crashlytics.recordException(throwable)
}
