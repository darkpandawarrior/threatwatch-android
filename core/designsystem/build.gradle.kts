plugins {
    id("threatwatch.android.library.compose")
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.core)
}
