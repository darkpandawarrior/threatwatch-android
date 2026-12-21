plugins {
    id("threatwatch.android.library.compose")
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.core)
    // Shape morphing for MorphingFab; stable, and the same engine Material 3's MaterialShapes uses.
    implementation(libs.androidx.graphics.shapes)
}
