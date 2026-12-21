plugins {
    id("threatwatch.android.feature")
}

dependencies {
    testImplementation(projects.core.uitest)
    implementation(projects.core.security)
}
