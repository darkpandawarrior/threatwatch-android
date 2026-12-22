plugins {
    id("threatwatch.android.library")
    id("threatwatch.hilt")
    alias(libs.plugins.kotlin.serialization)
}

// Linked into `:app` ONLY through `fakeImplementation`; the live flavor never sees this module.
dependencies {
    implementation(projects.core.network)
    // The in-process server is real library code here (not test code): the fake flavor runs it on-device.
    implementation(libs.okhttp.mockwebserver3)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.testing)
}
