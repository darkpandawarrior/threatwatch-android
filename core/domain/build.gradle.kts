plugins {
    id("threatwatch.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(projects.core.model)
    api(libs.kotlinx.coroutines.core)
    // Paging types appear in repository interfaces; paging-common is plain JVM.
    api(libs.androidx.paging.common)
    api(libs.javax.inject)
    testImplementation(projects.core.testing)
}
