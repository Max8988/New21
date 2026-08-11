package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM playlist_videos ORDER BY sortOrder ASC, addedTimestampMs ASC")
    fun getAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM playlist_videos WHERE isEnabled = 1 ORDER BY sortOrder ASC, addedTimestampMs ASC")
    suspend fun getEnabledVideos(): List<VideoEntity>

    @Query("SELECT * FROM playlist_videos WHERE id = :id")
    suspend fun getVideoById(id: Long): VideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoEntity>)

    @Update
    suspend fun updateVideo(video: VideoEntity)

    @Query("DELETE FROM playlist_videos WHERE id = :id")
    suspend fun deleteVideoById(id: Long)

    @Query("DELETE FROM playlist_videos")
    suspend fun deleteAllVideos()

    @Query("SELECT COUNT(*) FROM playlist_videos")
    suspend fun getVideoCount(): Int
}

@Dao
interface StreamSettingsDao {
    @Query("SELECT * FROM stream_settings WHERE id = 1")
    fun getSettingsFlow(): Flow<StreamSettingsEntity?>

    @Query("SELECT * FROM stream_settings WHERE id = 1")
    suspend fun getSettings(): StreamSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: StreamSettingsEntity)
}

@Dao
interface StreamLogDao {
    @Query("SELECT * FROM stream_logs ORDER BY timestampMs DESC LIMIT 200")
    fun getRecentLogs(): Flow<List<StreamLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: StreamLogEntity)

    @Query("DELETE FROM stream_logs")
    suspend fun clearAllLogs()
}
