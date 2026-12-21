plugins {
    id("threatwatch.android.library")
    id("threatwatch.hilt")
    alias(libs.plugins.kotlin.serialization)
}

// Linked into `:app` ONLY through `fakeImplementation`; the live flavor never sees this module.
dependencies {
    implementation(projects.core.network)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
}
