package io.github.darkpandawarrior.threatwatch.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import io.github.darkpandawarrior.threatwatch.core.database.FeedDao
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailDao
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
        backend: BackendId,
    ): ThreatWatchDatabase {
        // One file per backend, so that the stories of one are never shown as another's. A file for any other is
        // the cache of a server this build does not talk to: it is removed, as nothing would ever empty it.
        val name = "threatwatch-${backend.value.hashCode().toUInt()}.db"
        context.databaseList()
            .filter { it.startsWith("threatwatch") && it.endsWith(".db") && it != name }
            .forEach { context.deleteDatabase(it) }
        return Room.databaseBuilder(context, ThreatWatchDatabase::class.java, name).build()
    }

    @Provides
    fun feedDao(db: ThreatWatchDatabase): FeedDao = db.feedDao()

    @Provides
    fun storyDetailDao(db: ThreatWatchDatabase): StoryDetailDao = db.storyDetailDao()
}
