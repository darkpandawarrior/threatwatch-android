plugins {
    id("threatwatch.android.library")
    id("threatwatch.hilt")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(projects.core.domain)
    api(projects.core.model)
    api(libs.okhttp)
    api(libs.retrofit)
    implementation(libs.okhttp.logging)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.okhttp.mockwebserver)
}
