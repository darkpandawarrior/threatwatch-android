plugins {
    id("threatwatch.android.feature")
}

dependencies {
    testImplementation(projects.core.uitest)
    // AsyncPagingDataDiffer lets a unit test play the part of LazyPagingItems.
    testImplementation(libs.androidx.paging.runtime)
}
