plugins {
    id("threatwatch.android.feature")
}

dependencies {
    // `asSnapshot` plays the part of LazyPagingItems in ViewModel tests.
    testImplementation(libs.androidx.paging.testing)
}
