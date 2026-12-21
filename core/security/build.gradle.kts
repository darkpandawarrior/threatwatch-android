plugins {
    id("threatwatch.android.library.compose")
    id("threatwatch.hilt")
}

dependencies {
    api(projects.core.model)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.browser)
    implementation(libs.javax.inject)
}
