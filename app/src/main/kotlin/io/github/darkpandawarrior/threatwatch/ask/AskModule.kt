package io.github.darkpandawarrior.threatwatch.ask

import android.content.Context
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.R
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.Brief
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelState
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ScreenAsk
import io.github.darkpandawarrior.threatwatch.core.domain.ask.Understood
import java.util.Optional
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Module
@InstallIn(SingletonComponent::class)
internal interface OptionalAskModule {
    @BindsOptionalOf
    fun engine(): AskEngine
}

@Module
@InstallIn(SingletonComponent::class)
internal object ScreenAskModule {
    @Provides
    @Singleton
    @ScreenAsk
    fun engine(
        bound: Optional<AskEngine>,
        @ApplicationContext context: Context,
    ): AskEngine =
        bound.orElseGet {
            PlainAskEngine { count -> context.resources.getQuantityString(R.plurals.ask_plain_brief, count, count) }
        }
}

/**
 * ponytail: stands in until an [AskEngine] is bound, which then replaces it. It reads no story and no word list:
 * typed words search the text, and the brief only counts.
 */
internal class PlainAskEngine(
    private val counted: (Int) -> String,
) : AskEngine {
    override val model: StateFlow<ModelState> = MutableStateFlow(ModelState.Unsupported)

    override suspend fun refreshModel() = Unit

    override suspend fun downloadModel() = Unit

    override suspend fun understand(words: String): Understood = Understood(FeedQuery(text = words.trim()), emptyList(), AskSource.Rules)

    override suspend fun brief(storyKeys: List<String>): Brief {
        val lines = if (storyKeys.isEmpty()) emptyList() else listOf(BriefLine(counted(storyKeys.size), storyKeys))
        return Brief(lines, removed = 0, source = AskSource.Rules)
    }
}
