package com.beats.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "songs")
data class Song(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val genre: String,
    val mood: String,
    val vocals: String,
    val prompt: String,
    val lyrics: String,
    val bpm: Int?,
    val durationSec: Int,
    val filePath: String,
    /** Bar heights for the waveform, 0..1000 each, separated by commas. */
    val peaks: String,
    val createdAt: Long,
)

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY createdAt DESC")
    fun all(): Flow<List<Song>>

    @Query("SELECT * FROM songs WHERE id = :id")
    fun observe(id: Long): Flow<Song?>

    @Insert
    suspend fun insert(song: Song): Long

    @Query("UPDATE songs SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [Song::class], version = 1, exportSchema = false)
abstract class BeatsDb : RoomDatabase() {
    abstract fun songs(): SongDao
}
