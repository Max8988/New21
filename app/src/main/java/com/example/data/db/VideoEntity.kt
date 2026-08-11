package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlist_videos")
data class VideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val uriString: String,
    val durationMs: Long = 0,
    val resolution: String = "1080p",
    val sortOrder: Int = 0,
    val isEnabled: Boolean = true,
    val isDemoSample: Boolean = false,
    val mediaType: String = "VIDEO", // VIDEO, AUDIO
    val addedTimestampMs: Long = System.currentTimeMillis()
)
