import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android library: SDK levels, Java 17, namespace derived from the module path, JVM test deps. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.android.library")
            extensions.configure<LibraryExtension> {
                namespace = moduleNamespace()
                compileSdk { version = release(CompileSdk) { minorApiLevel = CompileSdkMinor } }
                defaultConfig { minSdk = MinSdk }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
            }
            dependencies {
                add("testImplementation", lib("junit"))
                add("testImplementation", lib("kotlin-test-junit"))
                add("testImplementation", lib("kotlinx-coroutines-test"))
                add("testImplementation", lib("turbine"))
            }
        }
}
