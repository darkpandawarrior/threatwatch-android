plugins {
    id("threatwatch.android.feature")
}

dependencies {
    // A deliberate exception to "features see only :core:domain and :core:designsystem". The debug console exists to
    // drive the backend (BackendControls), the session, the push token, the request log and the reporter, none of
    // which have a domain abstraction because nothing in production needs one. It is the only feature allowed
    // here, and it is shown only where the build has the debug menu (DEBUG_MENU in :app's build file).
    implementation(projects.core.network)
    implementation(projects.core.data)
    implementation(projects.core.security)
    testImplementation(projects.core.uitest)
    // The lab's tests attack the real server and client, as the app does.
    testImplementation(projects.core.networkFake)
}
