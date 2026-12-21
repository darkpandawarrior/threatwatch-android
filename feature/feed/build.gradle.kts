plugins {
    id("threatwatch.android.feature")
}

dependencies {
    // AsyncPagingDataDiffer lets a unit test play the part of LazyPagingItems.
    testImplementation(libs.androidx.paging.runtime)
}
