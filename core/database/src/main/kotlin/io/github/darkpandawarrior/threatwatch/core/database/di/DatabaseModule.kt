package io.github.darkpandawarrior.threatwatch.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
    ): ThreatWatchDatabase = Room.databaseBuilder(context, ThreatWatchDatabase::class.java, ThreatWatchDatabase.NAME).build()

    @Provides
    fun feedDao(db: ThreatWatchDatabase): FeedDao = db.feedDao()

    @Provides
    fun storyDetailDao(db: ThreatWatchDatabase): StoryDetailDao = db.storyDetailDao()
}
