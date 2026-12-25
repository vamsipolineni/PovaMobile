package com.pova.ui.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.pova.ui.data.CatalogItem
import org.json.JSONArray

/** One title on one shelf: Saved, Continue Watching, a profile's history, or a cached Home row. */
@Entity(tableName = "shelf_items", primaryKeys = ["shelf", "position"])
data class ShelfItemEntity(
    val shelf: String,
    val position: Int,
    val itemId: String,
    val type: String,
    val title: String,
    val posterUrl: String?,
    val backgroundUrl: String?,
    val logoUrl: String?,
    val posterShape: String,
    val description: String,
    val year: String,
    val rating: String,
    val genres: String,
    val addonName: String,
    val addonBaseUrl: String,
    val runtime: String,
    val country: String,
    val language: String,
    val status: String,
    val awards: String,
    val certification: String,
    val imdbKey: String?,
    val lastEpisodeId: String?,
    val lastEpisodeLabel: String?,
    val positionMs: Long,
    val durationMs: Long,
)

@Entity(tableName = "addons")
data class AddonEntity(@PrimaryKey val manifestUrl: String, val position: Int, val json: String)

@Entity(tableName = "watched")
data class WatchedEntity(@PrimaryKey val titleKey: String, val position: Int)

@Entity(tableName = "cached_rows", primaryKeys = ["baseUrl", "rowKey"])
data class CachedRowEntity(val baseUrl: String, val rowKey: String, val title: String, val savedAt: Long)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val addonName: String,
    val profileId: String,
    val url: String,
    val headers: String,
    val filePath: String,
    val status: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val plan: String,
    val createdAt: Long,
    /** Which film or episode this is, as JSON. Empty for downloads from before 1.4. */
    @ColumnInfo(defaultValue = "") val about: String = "",
)

/** How long one profile watched one title in one month ("2026-12"). */
@Entity(tableName = "watch_time", primaryKeys = ["month", "profileId", "titleKey"])
data class WatchTimeEntity(
    val month: String,
    val profileId: String,
    val titleKey: String,
    val title: String,
    val posterUrl: String?,
    /** Separated by commas. */
    val genres: String,
    val watchedMs: Long,
)

@Dao
interface WatchTimeDao {
    @Query("SELECT * FROM watch_time ORDER BY month, titleKey")
    suspend fun all(): List<WatchTimeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rows: List<WatchTimeEntity>)

    @Query("SELECT watchedMs FROM watch_time WHERE month = :month AND profileId = :profileId AND titleKey = :titleKey")
    suspend fun watched(month: String, profileId: String, titleKey: String): Long?

    @Transaction
    suspend fun add(row: WatchTimeEntity) {
        val before = watched(row.month, row.profileId, row.titleKey) ?: 0L
        put(listOf(row.copy(watchedMs = before + row.watchedMs)))
    }

    @Query("DELETE FROM watch_time")
    suspend fun clear()

    @Transaction
    suspend fun replaceAll(rows: List<WatchTimeEntity>) {
        clear()
        put(rows)
    }
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM shelf_items WHERE shelf NOT LIKE 'row|%' ORDER BY shelf, position")
    suspend fun libraryShelves(): List<ShelfItemEntity>

    @Query("SELECT * FROM shelf_items WHERE shelf = :shelf ORDER BY position")
    suspend fun shelf(shelf: String): List<ShelfItemEntity>

    @Query("DELETE FROM shelf_items WHERE shelf = :shelf")
    suspend fun clearShelf(shelf: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ShelfItemEntity>)

    @Transaction
    suspend fun replaceShelf(shelf: String, items: List<ShelfItemEntity>) {
        clearShelf(shelf)
        insertItems(items)
    }

    @Query("SELECT * FROM addons ORDER BY position")
    suspend fun addons(): List<AddonEntity>

    @Query("DELETE FROM addons")
    suspend fun clearAddons()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAddons(items: List<AddonEntity>)

    @Transaction
    suspend fun replaceAddons(items: List<AddonEntity>) {
        clearAddons()
        insertAddons(items)
    }

    @Query("SELECT * FROM watched ORDER BY position")
    suspend fun watched(): List<WatchedEntity>

    @Query("DELETE FROM watched")
    suspend fun clearWatched()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatched(items: List<WatchedEntity>)

    @Transaction
    suspend fun replaceWatched(items: List<WatchedEntity>) {
        clearWatched()
        insertWatched(items)
    }

    @Query("SELECT * FROM cached_rows")
    suspend fun cachedRows(): List<CachedRowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedRow(row: CachedRowEntity)

    @Query("DELETE FROM cached_rows WHERE baseUrl = :baseUrl AND rowKey = :rowKey")
    suspend fun deleteCachedRow(baseUrl: String, rowKey: String)

    @Transaction
    suspend fun saveCachedRow(row: CachedRowEntity, shelf: String, items: List<ShelfItemEntity>) {
        insertCachedRow(row)
        replaceShelf(shelf, items)
    }

    @Transaction
    suspend fun dropCachedRow(row: CachedRowEntity, shelf: String) {
        deleteCachedRow(row.baseUrl, row.rowKey)
        clearShelf(shelf)
    }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun all(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [
        ShelfItemEntity::class, AddonEntity::class, WatchedEntity::class,
        CachedRowEntity::class, DownloadEntity::class, WatchTimeEntity::class,
    ],
    version = 3,
    // 2 adds watch_time, 3 adds downloads.about.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
    exportSchema = true,
)
abstract class PovaDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun downloads(): DownloadDao
    abstract fun watchTime(): WatchTimeDao

    companion object {
        fun open(context: Context): PovaDatabase =
            Room.databaseBuilder(context, PovaDatabase::class.java, "pova.db").build()
    }
}

fun CatalogItem.toEntity(shelf: String, position: Int) = ShelfItemEntity(
    shelf, position, id, type, title, posterUrl, backgroundUrl, logoUrl, posterShape, description, year, rating,
    JSONArray(genres).toString(), addonName, addonBaseUrl, runtime, country, language, status, awards, certification,
    imdbKey, lastEpisodeId, lastEpisodeLabel, positionMs, durationMs,
)

fun ShelfItemEntity.toItem() = CatalogItem(
    id = itemId, type = type, title = title, posterUrl = posterUrl, backgroundUrl = backgroundUrl, logoUrl = logoUrl,
    posterShape = posterShape, description = description, year = year, rating = rating,
    genres = JSONArray(genres).let { a -> List(a.length()) { a.optString(it) } },
    addonName = addonName, addonBaseUrl = addonBaseUrl, runtime = runtime, country = country, language = language,
    status = status, awards = awards, certification = certification, imdbKey = imdbKey,
    lastEpisodeId = lastEpisodeId, lastEpisodeLabel = lastEpisodeLabel, positionMs = positionMs, durationMs = durationMs,
)
