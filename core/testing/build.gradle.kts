plugins {
    id("threatwatch.jvm.library")
}

// Shared test helpers (dispatcher rule, fakes, fixtures), consumed with testImplementation only.
dependencies {
    api(projects.core.model)
    api(projects.core.domain)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
}
