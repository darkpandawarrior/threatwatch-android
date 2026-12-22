plugins {
    id("threatwatch.android.library.compose")
}

// Helpers for Compose UI and screenshot tests, consumed with testImplementation only.
dependencies {
    api(projects.core.designsystem)
    api(projects.core.model)
    api(libs.androidx.paging.compose)
    api(libs.androidx.paging.common)
    api(libs.androidx.compose.ui.test.junit4)
    api(libs.roborazzi)
    api(libs.roborazzi.compose)
    api(libs.robolectric)
    api(libs.junit)
}

// The licences test reads this file, so a change to it has to run the tests again.
tasks.withType<Test>().configureEach { inputs.file(rootProject.file("THIRD_PARTY_NOTICES.md")) }
