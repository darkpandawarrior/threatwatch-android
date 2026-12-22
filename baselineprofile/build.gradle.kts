plugins {
    id("threatwatch.android.test")
    alias(libs.plugins.androidx.baselineprofile)
}

// Generates `baseline-prof.txt` for :app from a recorded user journey and times cold start with and without it.
// Both need a device or emulator: see docs/PERFORMANCE.md for the commands.
baselineProfile {
    // The connected device or emulator, not a Gradle managed device (no extra system image to download).
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
