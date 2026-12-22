// Puts every plugin artifact on the build classpath once. Modules apply them through the
// threatwatch.* convention plugins in build-logic, never by version.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
}

// The long, seeded scale proofs are the classes named *ScaleTest. `./gradlew scaleTest` runs only those;
// every other test task leaves them out. `-Pscale.seed=N` repeats a run with another seed, and one proof runs
// alone with `-Pscale :module:testTask --tests '*TheScaleTest'`.
val scaleRun =
    gradle.startParameter.taskNames.any { it.substringAfterLast(':') == "scaleTest" } || providers.gradleProperty("scale").isPresent
val scaleSeed = providers.gradleProperty("scale.seed")

subprojects {
    tasks.withType<Test>().configureEach {
        filter {
            if (scaleRun) includeTestsMatching("*ScaleTest") else excludeTestsMatching("*ScaleTest")
        }
        if (scaleRun) {
            scaleSeed.orNull?.let { systemProperty("scale.seed", it) }
            testLogging.showStandardStreams = true
            outputs.upToDateWhen { false }
        }
    }
}

tasks.register("scaleTest") {
    group = "verification"
    description = "Runs the seeded scale proofs."
    dependsOn(
        ":core:network-fake:testDebugUnitTest",
        ":core:data:testDebugUnitTest",
        ":feature:feed:testDebugUnitTest",
        ":feature:subscriptions:testDebugUnitTest",
        ":app:testFakeDebugUnitTest",
    )
}
