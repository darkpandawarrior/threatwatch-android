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
    testImplementation(libs.konsist)
}

// ModuleBoundaryTest reads the build files and sources of every module. Without these inputs Gradle would call
// the test up to date, or take it from the build cache, after a change in any other module.
tasks.test {
    inputs
        .files(
            rootProject.layout.projectDirectory.asFileTree.matching {
                include("settings.gradle.kts", "**/build.gradle.kts", "**/src/**/*.kt")
                exclude("**/build/**")
            },
        ).withPropertyName("checkedSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
