package io.github.darkpandawarrior.threatwatch.core.testing

import com.lemonappdev.konsist.api.Konsist
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROOT = "io.github.darkpandawarrior.threatwatch"

/** The one feature allowed to reach the data layer. DECISIONS.md says why. */
private const val DEBUG = ":feature:debug"

private val DATA_LAYER = setOf("core.data", "core.database", "core.network", "core.networkfake")

private val PURE_MODULES = listOf(":core:model", ":core:domain")

/** What the pure modules may import: the language, the JDK, plain JVM libraries and each other. */
private val PURE_IMPORTS =
    listOf(
        "kotlin.",
        "kotlinx.coroutines.",
        "kotlinx.serialization.",
        "java.",
        "javax.inject.",
        "$ROOT.core.model.",
        "$ROOT.core.domain.",
    )

/** The one Android library type in the domain: the repository interfaces return paged streams. */
private val PAGING_EXCEPTION = "Repositories.kt" to "androidx.paging.PagingData"

/** [target] is a module written as in a package name, such as `core.data`; [file] is where it is named. */
private data class Reference(val file: String, val target: String)

private data class Import(val file: String, val name: String)

/**
 * The module rules. Modules are read from settings.gradle.kts, so a new one is covered as soon as it is included.
 * Imports are read from the sources with Konsist and dependencies from the build files.
 */
class ModuleBoundaryTest {
    private val projectDir = File(Konsist.projectRootPath)

    private val modules =
        Regex("""include\(([^)]*)\)""")
            .findAll(code("settings.gradle.kts"))
            .flatMap { Regex("\"(:[^\"]+)\"").findAll(it.groupValues[1]) }
            .map { it.groupValues[1] }
            .toList()

    private val features = modules.filter { it.startsWith(":feature:") }

    @Test
    fun noFeatureDependsOnAnotherFeature() {
        assertTrue(DEBUG in features && features.size > 1, "Features not found in settings.gradle.kts: $modules")

        val offenders =
            features.flatMap { module ->
                val own = module.removePrefix(":").replace(':', '.')
                references(module).filter { it.target.startsWith("feature.") && it.target != own }
            }

        assertEquals(emptyList(), offenders)
    }

    @Test
    fun onlyTheDebugConsoleReachesTheDataLayer() {
        // The exception is also the known case: if it is not found, the search is broken and proves nothing.
        val known = references(DEBUG).filter { it.target == "core.data" }.map { it.file.substringAfterLast('.') }
        assertTrue("kt" in known && "kts" in known, "Expected $DEBUG to name core.data in code and in its build file")

        val offenders = (features - DEBUG).flatMap { module -> references(module).filter { it.target in DATA_LAYER } }

        assertEquals(emptyList(), offenders)
    }

    @Test
    fun modelAndDomainImportNothingFromAndroidOrAFramework() {
        val (excepted, offenders) =
            PURE_MODULES
                .flatMap { imports(it) }
                .filterNot { "/src/test/" in it.file }
                .filterNot { import -> PURE_IMPORTS.any { import.name.startsWith(it) } }
                .partition { it.file.substringAfterLast('/') to it.name == PAGING_EXCEPTION }

        assertTrue(excepted.isNotEmpty(), "Expected to find $PAGING_EXCEPTION")
        assertEquals(emptyList(), offenders)
    }

    /** Every module [module] names, in its imports, its build file or the convention plugin all features share. */
    private fun references(module: String): List<Reference> {
        val inCode =
            imports(module).mapNotNull { import ->
                Regex("""^${Regex.escape(ROOT)}\.((?:core|feature)\.\w+)""")
                    .find(import.name)
                    ?.let { Reference(import.file, it.groupValues[1]) }
            }
        val buildFiles =
            listOf(
                "${module.directory}/build.gradle.kts",
                "build-logic/convention/src/main/kotlin/AndroidFeatureConventionPlugin.kt",
            )
        // Both spellings: projects.core.networkFake and project(":core:network-fake").
        val dependency = Regex("""projects\.(core|feature)\.(\w+)|":(core|feature):([\w-]+)"""")
        val inBuild =
            buildFiles.flatMap { path ->
                dependency.findAll(code(path)).map { match ->
                    val (kind, name) = match.groupValues.drop(1).filter { it.isNotEmpty() }
                    Reference(path, "$kind.${name.replace("-", "").lowercase()}")
                }
            }
        return inCode + inBuild
    }

    private fun imports(module: String): List<Import> =
        Konsist
            .scopeFromDirectory("${module.directory}/src")
            .files
            .flatMap { file ->
                file.imports.map { Import(file.projectPath, if (it.isWildcard) "${it.name}.*" else it.name) }
            }

    private val String.directory get() = removePrefix(":").replace(':', '/')

    /** A build script without its comments, so a module named in prose does not count. */
    private fun code(path: String): String = File(projectDir, path).readText().replace(Regex("""/\*[\s\S]*?\*/|//.*"""), "")
}
