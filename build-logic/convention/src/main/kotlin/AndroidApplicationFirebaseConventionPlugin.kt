import com.android.build.api.dsl.ApplicationExtension
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Firebase for the app module: google-services + Crashlytics plugins, the BoM, Analytics (Crashlytics
 * breadcrumbs need it) and Crashlytics.
 *
 * Mapping-file upload talks to Firebase, so it is OFF unless `-Pthreatwatch.uploadMapping=true`.
 * That keeps a plain `./gradlew assembleRelease` working offline and against the placeholder
 * google-services.json.
 */
class AndroidApplicationFirebaseConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.google.gms.google-services")
            pluginManager.apply("com.google.firebase.crashlytics")

            dependencies {
                add("implementation", platform(lib("firebase-bom")))
                add("implementation", lib("firebase-analytics"))
                add("implementation", lib("firebase-crashlytics"))
            }

            // The VALUE, not the presence: -Pthreatwatch.uploadMapping=false must mean off. (`isPresent` read it as on.)
            val uploadMapping = providers.gradleProperty("threatwatch.uploadMapping").map { it.toBoolean() }.orElse(false)
            extensions.configure<ApplicationExtension> {
                buildTypes.configureEach {
                    configure<CrashlyticsExtension> {
                        mappingFileUploadEnabled = name == "release" && uploadMapping.get()
                    }
                }
            }
        }
}
