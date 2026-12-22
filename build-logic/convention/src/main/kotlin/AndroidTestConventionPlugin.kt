import com.android.build.api.dsl.TestExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** A `com.android.test` module that drives `:app` from outside its process (baseline profile generator, macrobenchmarks). */
class AndroidTestConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.android.test")
            extensions.configure<TestExtension> {
                namespace = moduleNamespace()
                compileSdk { version = release(CompileSdk) { minorApiLevel = CompileSdkMinor } }
                defaultConfig {
                    minSdk = MinSdk
                    targetSdk = TargetSdk
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                    // The app has a `backend` flavor dimension; profile and benchmark the in-process fake, which needs no server.
                    missingDimensionStrategy("backend", "fake")
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                targetProjectPath = ":app"
            }
        }
}
