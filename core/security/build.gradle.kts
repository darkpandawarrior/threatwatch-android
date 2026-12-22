plugins {
    id("threatwatch.android.library.compose")
    id("threatwatch.hilt")
}

dependencies {
    api(projects.core.model)
    // PushTarget turns untrusted extras into the domain's AlertTarget.
    api(projects.core.domain)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.browser)
    implementation(libs.javax.inject)
}
