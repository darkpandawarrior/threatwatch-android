import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Hilt via KSP. Works for the app and for library modules that contribute `@Module`s. */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.google.devtools.ksp")
            pluginManager.apply("com.google.dagger.hilt.android")
            // Hilt 2.61's processor drags in a kotlin-metadata-jvm that stops at Kotlin 2.4 metadata and
            // fails on 2.5-compiled classes. Pin every resolution of it to the project's Kotlin version.
            val kotlinVersion = libs.findVersion("kotlin").get().requiredVersion
            configurations.configureEach {
                resolutionStrategy.eachDependency {
                    if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
                        useVersion(kotlinVersion)
                    }
                }
            }
            dependencies {
                add("implementation", lib("hilt-android"))
                add("ksp", lib("hilt-compiler"))
            }
        }
}
