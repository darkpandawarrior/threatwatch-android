import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android library with Compose: compiler plugin, BoM, Material 3, previews. */
class AndroidLibraryComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("threatwatch.android.library")
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
            extensions.configure<LibraryExtension> {
                buildFeatures { compose = true }
            }
            dependencies {
                add("implementation", platform(lib("androidx-compose-bom")))
                add("implementation", lib("androidx-compose-ui"))
                add("implementation", lib("androidx-compose-foundation"))
                add("implementation", lib("androidx-compose-material3"))
                add("implementation", lib("androidx-compose-ui-tooling-preview"))
                add("debugImplementation", lib("androidx-compose-ui-tooling"))
            }
        }
}
