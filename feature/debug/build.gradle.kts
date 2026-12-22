plugins {
    id("threatwatch.android.feature")
}

dependencies {
    // A deliberate exception to "features see only :core:domain and :core:designsystem". The debug console exists to
    // drive the backend (BackendControls), the session, the push token, the request log and the reporter, none of
    // which have a domain abstraction because nothing in production needs one. It is the only feature allowed
    // here, and it is shown only in debuggable builds (see the bottom bar in :app).
    implementation(projects.core.network)
    implementation(projects.core.data)
    implementation(projects.core.security)
    testImplementation(projects.core.uitest)
}
