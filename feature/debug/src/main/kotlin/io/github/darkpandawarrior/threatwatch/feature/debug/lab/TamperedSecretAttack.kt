package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.util.Base64
import javax.inject.Inject
import kotlin.random.Random

/**
 * Seals a made up secret with the box that seals the push token, then tries to open a copy for every byte of the
 * sealed value with one bit of that byte flipped, and the untouched value under another purpose. Nothing is stored.
 */
class TamperedSecretAttack
    @Inject
    constructor(
        private val box: SecretBox,
    ) : Attack {
        override val order = 7
        override val info =
            AttackInfo(
                id = "tampered-secret",
                title = "Flip a bit in the sealed push token",
                does = "Seals a test secret, changes one byte at a time and tries to open each copy.",
                why =
                    "The seal is AES-256-GCM with a key that stays in the Android Keystore, so any changed byte fails " +
                        "the authentication tag. The purpose is bound in, so a value sealed for one field does not open as another.",
                defence = "AesGcmSecretBox",
                test = "SecretBoxTest, PushTokenStoreSealedTest",
            )

        override fun run(seed: Long) =
            flow {
                val random = Random(seed)
                val secret = "lab-token-${random.nextLong(Long.MAX_VALUE)}"
                val sealed = box.seal(secret, PURPOSE)
                val intact = box.open(sealed, PURPOSE) == secret
                var opened = 0

                suspend fun attempt(
                    copy: String,
                    purpose: String,
                ) {
                    val landed =
                        try {
                            box.open(copy, purpose) != null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // open() promises null; an exception would reach whoever reads the token.
                            true
                        }
                    if (landed) opened++
                    emit(AttackEvent.Shot(landed))
                }

                val copies = tampered(sealed, random)
                copies.forEach { attempt(it, PURPOSE) }
                attempt(sealed, "$PURPOSE-other")
                val facts = arrayOf(Fact("${copies.size + 1}", "changed copies"), Fact("$opened", "opened"), Fact(if (intact) "yes" else "no", "untouched one opens"))
                emit(
                    if (!intact) {
                        notTested("The untouched value did not open either, so refusing the copies proves nothing.", *facts)
                    } else {
                        verdict(opened == 0, *facts)
                    },
                )
            }.flowOn(Dispatchers.Default)

        private companion object {
            const val PURPOSE = "attack-lab"
        }

        @Module
        @InstallIn(SingletonComponent::class)
        interface Bind {
            @Binds
            @IntoSet
            fun attack(attack: TamperedSecretAttack): Attack
        }
    }

/**
 * One copy of [sealed] for every byte, each with one bit of that byte flipped. The bytes are the ones after the
 * version prefix, decoded, so a flip cannot land in padding that decodes to the same value.
 */
internal fun tampered(
    sealed: String,
    random: Random,
): List<String> {
    val prefix = sealed.substringBefore(':', "").let { if (it.isEmpty()) "" else "$it:" }
    val body = sealed.removePrefix(prefix)
    val decoded = if (prefix.isEmpty()) null else runCatching { Base64.getDecoder().decode(body) }.getOrNull()
    val bytes = decoded ?: body.toByteArray()
    return bytes.indices.map { at ->
        val copy = bytes.copyOf()
        copy[at] = (copy[at].toInt() xor (1 shl random.nextInt(7))).toByte()
        prefix + if (decoded == null) String(copy) else Base64.getEncoder().encodeToString(copy)
    }
}
