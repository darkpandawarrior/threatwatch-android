package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.security.AesGcmSecretBox
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import kotlinx.coroutines.runBlocking
import org.junit.Test
import javax.crypto.KeyGenerator
import kotlin.test.assertEquals

class TamperedSecretAttackTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `the sealed box opens no changed copy`() =
        runBlocking {
            val run = TamperedSecretAttack(AesGcmSecretBox { key }).play()

            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertEquals("0", run.facts[1])
            assertEquals(run.facts[0].toInt(), run.card.bounced)
        }

    @Test
    fun `a box that opens nothing, the untouched value too, is not tested`() =
        runBlocking {
            val shut =
                object : SecretBox {
                    override fun seal(
                        plain: String,
                        purpose: String,
                    ) = SecretBox.Plain.seal(plain, purpose)

                    override fun open(
                        sealed: String,
                        purpose: String,
                    ): String? = null
                }

            val run = TamperedSecretAttack(shut).play()

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
        }

    @Test
    fun `a box that does not authenticate is reported as got through`() =
        runBlocking {
            val run = TamperedSecretAttack(SecretBox.Plain).play()

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            assertEquals(run.facts[0].toInt(), run.card.landed)
        }
}
