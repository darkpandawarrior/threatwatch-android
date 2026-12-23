package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import java.time.temporal.ChronoUnit

/** Which app this evidence is about. */
internal fun buildLine(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    return "${context.packageName} ${info.versionName}, ${if (debuggable) "debuggable" else "not debuggable"}, Android API ${Build.VERSION.SDK_INT}"
}

/**
 * The lab's evidence as plain text: what was run, when, with which seed, what was measured, and what the app does
 * not stop. It holds only what the screen shows, so no token or id of the app's can be in it.
 */
internal fun labReport(
    state: LabState,
    build: String,
    open: List<Pair<String, String>>,
): String =
    buildString {
        appendLine("ThreatWatch attack lab")
        appendLine("Build: $build")
        appendLine(
            "Held ${state.count(AttackOutcome.Held)}, got through ${state.count(AttackOutcome.GotThrough)}, " +
                "not tested ${state.count(AttackOutcome.NotTested)}",
        )
        state.cards.forEachIndexed { index, card ->
            appendLine()
            appendLine("${index + 1}. ${card.info.title}")
            val verdict = card.verdict
            if (verdict == null) {
                appendLine("   Not run.")
                return@forEachIndexed
            }
            val result =
                when (verdict.outcome) {
                    AttackOutcome.Held -> "HELD"
                    AttackOutcome.GotThrough -> if (verdict.byChoice) "GETS THROUGH, BY CHOICE" else "GOT THROUGH"
                    AttackOutcome.NotTested -> "NOT TESTED"
                }
            appendLine("   $result, seed ${card.seed}, started ${card.startedAt?.truncatedTo(ChronoUnit.SECONDS)}, took ${card.tookMs} ms")
            appendLine("   Shots: ${card.shots}, ${card.bounced} bounced, ${card.landed} got over, ${card.waiting} judged together")
            verdict.facts.forEach { appendLine("   ${it.label}: ${it.value}") }
            verdict.note?.lines()?.forEach { appendLine("   $it") }
            appendLine("   Class: ${card.info.defence}. Test: ${card.info.test}")
        }
        appendLine()
        appendLine("What gets through today (known gaps, written and not measured)")
        open.forEach { (threat, stop) -> appendLine("- $threat Would stop it: $stop") }
    }
