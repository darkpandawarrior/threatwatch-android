import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.kotlin.dsl.getByType

/** The one place SDK levels and the JDK level live. Every module in the build reads these. */
internal const val CompileSdk = 37

/** Compose 1.13 (BoM 2026.12) requires compileSdk 37.1 or later; 37.1 is the oldest platform that satisfies it. */
internal const val CompileSdkMinor = 1
internal const val TargetSdk = 37
internal const val MinSdk = 26

/** Java 17 source/target keeps the build runnable on any JDK 17+ (Android Studio's, CI's, a laptop's). */
internal const val JavaLevel = 17

internal const val RootPackage = "io.github.darkpandawarrior.threatwatch"

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun Project.lib(alias: String): Provider<MinimalExternalModuleDependency> = libs.findLibrary(alias).get()

/** `:core:network-fake` -> `io.github.darkpandawarrior.threatwatch.core.networkfake`. */
internal fun Project.moduleNamespace(): String =
    RootPackage + "." + path.removePrefix(":").split(":").joinToString(".") { it.replace("-", "") }
