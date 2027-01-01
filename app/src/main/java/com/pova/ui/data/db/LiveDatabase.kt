package com.pova.ui.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "channels", primaryKeys = ["playlist", "position"])
data class ChannelEntity(
    val playlist: String, val position: Int, val channelKey: String, val name: String, val groupName: String, val logo: String?, val url: String,
    /** One header on each line: "Name: value". */
    val headers: String,
    val guideId: String,
)

@Entity(tableName = "programmes", primaryKeys = ["playlist", "guideId", "start"], indices = [Index("playlist", "end")])
data class ProgrammeEntity(
    val playlist: String, val guideId: String, val start: Long, val end: Long, val title: String, val about: String, val picture: String?,
    /** The name of an [com.pova.ui.data.EventKind], or nothing. */
    @ColumnInfo(defaultValue = "") val event: String = "",
)

@Dao
interface LiveDao {
    @Query("SELECT * FROM channels ORDER BY playlist, position")
    suspend fun channels(): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE playlist = :playlist ORDER BY position")
    suspend fun channels(playlist: String): List<ChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putChannels(rows: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlist = :playlist")
    suspend fun clearChannels(playlist: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putProgrammes(rows: List<ProgrammeEntity>)

    @Query("DELETE FROM programmes WHERE playlist = :playlist")
    suspend fun clearProgrammes(playlist: String)

    /** What is on, and what follows it. */
    @Query("SELECT * FROM programmes WHERE playlist = :playlist AND guideId = :guideId AND `end` > :now ORDER BY start LIMIT 2")
    suspend fun upNext(playlist: String, guideId: String, now: Long): List<ProgrammeEntity>

    @Query("SELECT * FROM programmes WHERE playlist = :playlist AND guideId = :guideId AND `end` > :from AND start < :to ORDER BY start")
    suspend fun between(playlist: String, guideId: String, from: Long, to: Long): List<ProgrammeEntity>

    /** The events that are on now, those that began last first. */
    @Query("SELECT * FROM programmes WHERE `end` > :now AND start <= :now AND event != '' ORDER BY start DESC LIMIT 300")
    suspend fun eventsNow(now: Long): List<ProgrammeEntity>

}

/**
 * Channels and guides. They can always be fetched again, so they live apart from the library: a new shape of these tables may simply start empty,
 * and nothing that goes wrong here can touch what somebody saved.
 */
@Database(entities = [ChannelEntity::class, ProgrammeEntity::class], version = 2, exportSchema = false)
abstract class LiveDatabase : RoomDatabase() {
    abstract fun live(): LiveDao

    companion object {
        /** Channels from a file on the phone are not fetched again by themselves, so they have to come along. */
        internal val WithEvents = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL("ALTER TABLE programmes ADD COLUMN event TEXT NOT NULL DEFAULT ''")
        }

        fun open(context: Context): LiveDatabase =
            Room.databaseBuilder(context, LiveDatabase::class.java, "live.db").addMigrations(WithEvents).fallbackToDestructiveMigration().build()
    }
}
