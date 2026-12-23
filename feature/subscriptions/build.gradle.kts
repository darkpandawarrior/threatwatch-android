plugins {
    id("threatwatch.android.feature")
}

dependencies {
    testImplementation(projects.core.uitest)
    // Export follows the TLP sharing rule, which lives there.
    implementation(projects.core.security)
    // AsyncPagingDataDiffer lets a unit test play the part of LazyPagingItems.
    testImplementation(libs.androidx.paging.runtime)
}
