package io.github.darkpandawarrior.threatwatch.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One cached feed row. [position] is the row's index in the server's ordering (offset + index in page),
 * which is what the feed is sorted by: the server order is the only order that stays correct across pages.
 * Times are epoch milliseconds; this module knows nothing about `:core:model`, mapping lives in `:core:data`.
 */
@Entity(tableName = "story_cards")
data class StoryCardEntity(
    @PrimaryKey @ColumnInfo(name = "activity_key") val activityKey: String,
    val title: String,
    @ColumnInfo(name = "at_a_glance") val atAGlance: String,
    @ColumnInfo(name = "published_at") val publishedAt: Long,
    @ColumnInfo(name = "section_label") val sectionLabel: String,
    @ColumnInfo(name = "read_time_minutes") val readTimeMinutes: Int,
    val position: Int,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)

/**
 * A story opened in full. The body is one serialized text column rather than a column per field: the
 * story has eight list fields, nothing ever queries or filters by them, and a detail is always read and
 * written whole, so eight type converters and a wide table would buy nothing. The format is the data
 * layer's business (it stores the wire DTO's JSON, which already tolerates missing fields).
 */
@Entity(tableName = "story_details")
data class StoryDetailEntity(
    @PrimaryKey @ColumnInfo(name = "activity_key") val activityKey: String,
    val json: String,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)

/**
 * Where the offset-based feed resumes. One row per cached query ([id] is [FEED_KEY]); [nextOffset] is null
 * once the server said there is no next page, which is how the mediator knows the end is reached without
 * asking the network again. [total] is the server's `count` for the query. [lastRefreshedAt] is the freshness
 * clock and drives "showing stories from 14:05"; an append does not move it, only a refresh does.
 */
@Entity(tableName = "remote_keys")
data class RemoteKeysEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "next_offset") val nextOffset: Int?,
    val total: Int,
    @ColumnInfo(name = "last_refreshed_at") val lastRefreshedAt: Long,
)

/** The only cached query: the unfiltered, unsearched feed. */
const val FEED_KEY = "feed"
