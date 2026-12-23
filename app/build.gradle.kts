import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuildConfigField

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

    // Robolectric needs the merged resources and manifest on the unit-test classpath.
    testOptions { unitTests { isIncludeAndroidResources = true } }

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
            // Signed with the debug key so the release build installs without any signing setup.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

/** Hands ManifestPolicyTest the manifest that ships: the merged release manifest of the flavor under test. */
class MergedManifestArgument(
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) val manifest: Provider<RegularFile>,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-Dthreatwatch.mergedManifest=${manifest.get().asFile.absolutePath}")
}

androidComponents {
    // BuildConfig.DEBUG_MENU: the debug menu, with everything it needs. Every fake build has it, release included,
    // because its controls act on the server inside the app and this phone (test crashes also go to Firebase). A live
    // build talks to a real server, so only its debug build has it: a shipped one does not hand out
    // the push token, forced failures or the screenshot switch. It says nothing about android:debuggable, which the
    // build type alone decides.
    onVariants { variant ->
        val menu = variant.flavorName == "fake" || variant.buildType == "debug"
        variant.buildConfigFields?.put("DEBUG_MENU", BuildConfigField("boolean", menu.toString(), null))
    }
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val testTasks = "test" + variant.flavorName.orEmpty().replaceFirstChar(Char::uppercase)
        tasks.withType<Test>().matching { it.name.startsWith(testTasks) }.configureEach {
            jvmArgumentProviders.add(MergedManifestArgument(manifest))
        }
    }
}

// The profile is recorded on the fake flavor (no server needed) and shipped in both: the classes are the same.
baselineProfile {
    mergeIntoMain = true
    // Our code and a fixed list of libraries. Compose, the lifecycle and the other AndroidX UI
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
    implementation(projects.feature.insights)
    implementation(projects.feature.debug)
    // The fake backend exists only in the fake flavor; `:app:dependencies` for liveDebug must not list it.
    "fakeImplementation"(projects.core.networkFake)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    // The app lock's prompt, on every version back to Android 8 and without needing a FragmentActivity.
    implementation(libs.androidx.biometric)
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
    // Makes the assisted factory of each @HiltWorker here; the Hilt convention plugin adds Dagger's compiler only.
    "ksp"(libs.androidx.hilt.compiler)
    // Functions the phone's assistant can call, on Android 16 and later. See SECURITY.md.
    implementation(libs.androidx.appfunctions)
    "ksp"(libs.androidx.appfunctions.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Robolectric and the compose test rule, for the tests that drive MainActivity and the navigation host.
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.work.testing)
    testImplementation(projects.core.testing)
}
