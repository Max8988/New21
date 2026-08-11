package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stream_logs")
data class StreamLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long = System.currentTimeMillis(),
    val level: String = "INFO", // INFO, WARN, ERROR, SUCCESS
    val message: String,
    val category: String = "SYSTEM" // RTMP, PLAYLIST, RECONNECT, SYSTEM
)
