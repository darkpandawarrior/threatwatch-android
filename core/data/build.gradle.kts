plugins {
    id("threatwatch.android.library")
    id("threatwatch.hilt")
}

android {
    // Robolectric needs the merged resources to resolve R.string and plurals in notification tests.
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.model)
    implementation(projects.core.network)
    // api: `:app` must see the Hilt module that provides the database through this module's classpath.
    api(projects.core.database)
    implementation(projects.core.security)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    "ksp"(libs.androidx.hilt.compiler)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.mlkit.genai.schema)
    "ksp"(libs.mlkit.genai.schema.compiler)

    testImplementation(projects.core.testing)
    // The seeded backend, for the one test that pins the numbers the demo data gives the radar.
    testImplementation(projects.core.networkFake)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.robolectric)
}
