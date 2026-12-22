package io.github.darkpandawarrior.threatwatch.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** The cached feed rows and their resume key. The multi-step writes are `@Transaction`s. */
@Dao
abstract class FeedDao {
    @Query("SELECT * FROM story_cards ORDER BY position ASC")
    abstract fun pagingSource(): PagingSource<Int, StoryCardEntity>

    /** The first [limit] cached rows in server order: what a home-screen widget shows. */
    @Query("SELECT * FROM story_cards ORDER BY position ASC LIMIT :limit")
    abstract suspend fun head(limit: Int): List<StoryCardEntity>

    @Query("SELECT COUNT(*) FROM story_cards")
    abstract suspend fun count(): Int

    @Query("SELECT * FROM remote_keys WHERE id = :id")
    abstract suspend fun remoteKeys(id: String): RemoteKeysEntity?

    /** When the saved feed was last current, in epoch milliseconds, again after every write; null with nothing saved. */
    @Query("SELECT last_refreshed_at FROM remote_keys WHERE id = :id")
    abstract fun refreshedAt(id: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertCards(cards: List<StoryCardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertKeys(keys: RemoteKeysEntity)

    @Query("DELETE FROM story_cards")
    abstract suspend fun deleteCards()

    @Query("DELETE FROM remote_keys")
    abstract suspend fun deleteKeys()

    /** A refresh replaces everything: clear and insert are one transaction, so a reader never sees half a refresh. */
    @Transaction
    open suspend fun replaceAll(
        cards: List<StoryCardEntity>,
        keys: RemoteKeysEntity,
    ) {
        deleteCards()
        deleteKeys()
        insertCards(cards)
        insertKeys(keys)
    }

    /** An append adds the next page and moves the resume key, atomically. */
    @Transaction
    open suspend fun append(
        cards: List<StoryCardEntity>,
        keys: RemoteKeysEntity,
    ) {
        insertCards(cards)
        insertKeys(keys)
    }

    @Transaction
    open suspend fun clear() {
        deleteCards()
        deleteKeys()
    }
}

@Dao
interface StoryDetailDao {
    @Query("SELECT * FROM story_details WHERE activity_key = :key")
    suspend fun get(key: String): StoryDetailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(detail: StoryDetailEntity)

    @Query("DELETE FROM story_details")
    suspend fun deleteAll()
}
