package io.github.darkpandawarrior.threatwatch.feature.story

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.security.SecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.security.StoryExit
import javax.inject.Inject

/** The Share button: the same offer that enables it and decides whether it asks first. */
internal class ShareExit
    @Inject
    constructor() : StoryExit {
        override val route = "Share"

        override fun lets(story: Story): String? =
            shareOffer(story)?.let {
                (if (it.asksFirst) "asks first, then " else "") + "the marking, title and source link leave"
            }
    }

/** Listen: the real narrator, with an engine that only notes that it was asked to get ready. */
internal class ListenExit
    @Inject
    constructor() : StoryExit {
        override val route = "Listen"

        override fun lets(story: Story): String? {
            var asked = false
            val engine =
                object : SpeechEngine {
                    override fun prepare(onResult: (SpeechProblem?) -> Unit) {
                        asked = true
                    }

                    override fun speak(
                        text: String,
                        rate: Float,
                        onFinished: (Boolean) -> Unit,
                    ) = false

                    override fun stop() = Unit

                    override fun shutdown() = Unit
                }
            val focus =
                object : SpeechFocus {
                    override fun request(onLost: () -> Unit) = false

                    override fun abandon() = Unit
                }
            StoryNarrator(engine, focus).play(story)
            return "the story is handed to the speech engine".takeIf { asked }
        }
    }

/** Screenshots and recordings: the rule the story screen applies to its window. */
internal class CaptureExit
    @Inject
    constructor(
        private val policy: SecurityPolicy,
    ) : StoryExit {
        override val route = "Screenshot"

        override fun lets(story: Story): String? {
            val secure = secureFor(StoryDetailState.Loaded(story), policy, policy.screenProtectionEnabled.value)
            if (secure) return null
            return if (policy.screenProtectionEnabled.value) {
                "the screen can be captured"
            } else {
                "screen protection is switched off in the debug console"
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal interface StoryExitModule {
    @Binds
    @IntoSet
    fun share(exit: ShareExit): StoryExit

    @Binds
    @IntoSet
    fun listen(exit: ListenExit): StoryExit

    @Binds
    @IntoSet
    fun capture(exit: CaptureExit): StoryExit
}
