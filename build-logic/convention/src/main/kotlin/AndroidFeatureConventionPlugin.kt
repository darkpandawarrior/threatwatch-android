import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * A feature module is a Compose library with Hilt plus the three core modules a screen needs.
 * Features never depend on other features and never on `:core:data` or `:core:network`: they see
 * repository interfaces from `:core:domain`, and `:app` wires the implementations.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("threatwatch.android.library.compose")
            pluginManager.apply("threatwatch.hilt")
            pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
            dependencies {
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:domain"))
                add("implementation", project(":core:model"))
                add("implementation", lib("androidx-lifecycle-runtime-compose"))
                add("implementation", lib("androidx-lifecycle-viewmodel-compose"))
                add("implementation", lib("androidx-hilt-navigation-compose"))
                add("implementation", lib("androidx-navigation-compose"))
                add("implementation", lib("androidx-paging-compose"))
                add("implementation", lib("kotlinx-serialization-json"))
                add("implementation", lib("kotlinx-coroutines-android"))
                add("testImplementation", project(":core:testing"))
            }
        }
}
