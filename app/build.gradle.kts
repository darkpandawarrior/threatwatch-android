plugins {
    id("threatwatch.android.application")
    id("threatwatch.hilt")
    id("threatwatch.android.application.firebase")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "io.github.darkpandawarrior.threatwatch"

    defaultConfig {
        applicationId = "io.github.darkpandawarrior.threatwatch"
        versionCode = 1
        versionName = "1.0.0"
    }

    buildFeatures { buildConfig = true }

    lint {
        // Security-category checks that are warnings by default become build failures here.
        error +=
            setOf(
                "UnspecifiedImmutableFlag", "UnsafeIntentLaunch", "ExportedReceiver", "ExportedService",
                "ExportedContentProvider", "AllowBackup", "HardcodedDebugMode", "SetJavaScriptEnabled",
                "AddJavascriptInterface", "TrustAllX509TrustManager", "BadHostnameVerifier", "SSLCertificateSocketFactoryCreateSocket",
                "SSLCertificateSocketFactoryGetInsecure", "UnprotectedSMSBroadcastReceiver", "WorldReadableFiles", "WorldWriteableFiles",
            )
    }

    flavorDimensions += "backend"
    productFlavors {
        // fake: in-process backend (`:core:network-fake`), works with no server and no network.
        create("fake") {
            dimension = "backend"
            isDefault = true
            buildConfigField("String", "API_BASE_URL", "\"https://fake.local/api/v1/\"")
        }
        // live: the real API. Override the placeholder with -Pthreatwatch.liveBaseUrl=https://host/api/v1/
        create("live") {
            dimension = "backend"
            val liveBaseUrl =
                providers.gradleProperty("threatwatch.liveBaseUrl").orElse("https://api.example.com/api/v1/").get()
            buildConfigField("String", "API_BASE_URL", "\"$liveBaseUrl\"")
            // Dev-only bearer token for the live API (-Pthreatwatch.liveToken=...). Empty by default; a real
            // build would exchange a refresh token instead (see LiveTokenSource).
            val liveToken = providers.gradleProperty("threatwatch.liveToken").orElse("").get()
            buildConfigField("String", "LIVE_TOKEN", "\"$liveToken\"")
            // Certificate pins for the live host: -Pthreatwatch.livePins=sha256/AAA...=,sha256/BBB...= (primary
            // plus at least one backup). Empty = pinning off; see SECURITY.md for why and how to rotate.
            val livePins = providers.gradleProperty("threatwatch.livePins").orElse("").get()
            buildConfigField("String", "LIVE_PINS", "\"$livePins\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the debug key so a reviewer can install the release build as-is.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

// The profile is recorded on the fake flavor (no server needed) and shipped in both: the classes are the same.
baselineProfile {
    mergeIntoMain = true
    // Our code and the libraries that ship no profile of their own. Compose, the lifecycle and the other AndroidX UI
    // libraries carry theirs, and listing them again would only grow this file. In my runs the plugin did not apply this
    // filter to the merged file, so `baselineprofile/trim-profile.py` applies the same list after generating.
    filter {
        include("io.github.darkpandawarrior.threatwatch.**")
        include("androidx.paging.**")
        include("androidx.room.**")
        include("androidx.work.**")
        include("androidx.datastore.**")
        include("androidx.glance.**")
        include("okhttp3.**")
        include("okio.**")
        include("retrofit2.**")
        include("dagger.**")
        include("kotlinx.serialization.**")
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.network)
    implementation(projects.core.data)
    implementation(projects.core.security)
    implementation(projects.core.designsystem)
    implementation(projects.feature.feed)
    implementation(projects.feature.story)
    implementation(projects.feature.subscriptions)
    implementation(projects.feature.alerts)
    implementation(projects.feature.debug)
    // The fake backend exists only in the fake flavor; `:app:dependencies` for liveDebug must not list it.
    "fakeImplementation"(projects.core.networkFake)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.glance.appwidget)
    // Reads the baseline profile at install time so the first launch is already partly compiled.
    implementation(libs.androidx.profileinstaller)
    "baselineProfile"(projects.baselineprofile)
    implementation(libs.androidx.hilt.work)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
