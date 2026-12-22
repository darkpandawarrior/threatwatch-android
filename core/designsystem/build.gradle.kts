plugins {
    id("threatwatch.android.library.compose")
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.core)
    // Shape morphing for MorphingFab; stable, and the same engine Material 3's MaterialShapes uses.
    implementation(libs.androidx.graphics.shapes)
    // The notification permission banner: the permission launcher, platform notification checks, ON_RESUME refresh.
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // navigateOnce: every screen that opens another does it through this.
    implementation(libs.androidx.navigation.compose)
    // List and detail side by side on wide windows (tablet, unfolded foldable): the canonical Material 3 layout.
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    testImplementation(projects.core.uitest)
}
