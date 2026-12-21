import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Application module: AGP application + Compose compiler + the shared SDK levels. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            // AGP 9 has built-in Kotlin, so there is no kotlin.android plugin to apply.
            pluginManager.apply("com.android.application")
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
            extensions.configure<ApplicationExtension> {
                compileSdk { version = release(CompileSdk) { minorApiLevel = CompileSdkMinor } }
                defaultConfig {
                    minSdk = MinSdk
                    targetSdk = TargetSdk
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                buildFeatures { compose = true }
            }
        }
}
