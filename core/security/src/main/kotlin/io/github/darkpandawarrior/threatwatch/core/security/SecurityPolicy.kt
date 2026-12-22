package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the app protects, decided in one place so a screen asks a question instead of hard-coding a rule.
 *
 * Today: TLP-aware screen protection. Traffic Light Protocol marks how far a report may be shared. AMBER,
 * AMBER+STRICT and RED are restricted to a named audience, so the screen showing one must not be
 * screenshotted, screen-recorded or left as a thumbnail in the recents list. CLEAR and GREEN are
 * shareable, so they stay capturable.
 */
interface SecurityPolicy {
    /**
     * Master switch. `true` in every normal run. The debug screen can turn it off so a demo or a store
     * screenshot is possible (bind [SecurityPolicyControls]).
     */
    val screenProtectionEnabled: StateFlow<Boolean>

    /**
     * Should a window showing content of this [tlp] be secure? `null` means "not known yet" (the story is
     * still loading) and fails closed, as does [Tlp.Unknown]: a report whose marking we could not read is
     * treated as restricted.
     */
    fun requiresSecureWindow(tlp: Tlp?): Boolean =
        when (tlp) {
            Tlp.Clear, Tlp.Green -> false
            Tlp.Amber, Tlp.AmberStrict, Tlp.Red, Tlp.Unknown, null -> true
        }
}

/** The debug screen's handle on the master switch, separate from [SecurityPolicy] so ordinary code does not get it. */
interface SecurityPolicyControls {
    fun setScreenProtectionEnabled(enabled: Boolean)
}

class DefaultSecurityPolicy : SecurityPolicy, SecurityPolicyControls {
    private val enabled = MutableStateFlow(true)
    override val screenProtectionEnabled: StateFlow<Boolean> = enabled.asStateFlow()

    override fun setScreenProtectionEnabled(enabled: Boolean) {
        this.enabled.value = enabled
    }
}
