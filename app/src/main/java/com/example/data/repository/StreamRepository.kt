package com.example.data.repository

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.db.StreamLogEntity
import com.example.data.db.StreamSettingsEntity
import com.example.data.db.VideoEntity
import com.example.util.SampleVideoGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class StreamRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val videoDao = database.videoDao()
    private val settingsDao = database.streamSettingsDao()
    private val logDao = database.streamLogDao()

    val allVideos: Flow<List<VideoEntity>> = videoDao.getAllVideos()
    val streamSettings: Flow<StreamSettingsEntity?> = settingsDao.getSettingsFlow()
    val recentLogs: Flow<List<StreamLogEntity>> = logDao.getRecentLogs()

    suspend fun initializeDefaultsIfEmpty() = withContext(Dispatchers.IO) {
        // Initialize settings if empty
        val currentSettings = settingsDao.getSettings()
        if (currentSettings == null) {
            settingsDao.saveSettings(
                StreamSettingsEntity(
                    id = 1,
                    platformName = "Kick.com",
                    rtmpUrl = "rtmps://fa723fc1b171.global-contribute.live-video.net/app/",
                    streamKey = "sk_us-west-2_IWx0cC6UXNw3_pL6szDqokkELfAb3yhKG8ImLDb4D18",
                    resolutionWidth = 1920,
                    resolutionHeight = 1080,
                    targetBitrateKbps = 4500,
                    targetFps = 30,
                    audioBitrateKbps = 128,
                    autoReconnect = true,
                    reconnectDelaySeconds = 5,
                    loopMode = "LOOP_ALL"
                )
            )
            insertLog("INFO", "Initialized default Kick 24/7 stream settings", "SYSTEM")
        } else if (currentSettings.streamKey.isBlank()) {
            val updated = currentSettings.copy(
                rtmpUrl = "rtmps://fa723fc1b171.global-contribute.live-video.net/app/",
                streamKey = "sk_us-west-2_IWx0cC6UXNw3_pL6szDqokkELfAb3yhKG8ImLDb4D18"
            )
            settingsDao.saveSettings(updated)
            insertLog("INFO", "Updated default stream key and RTMP URL", "SYSTEM")
        }

        // Initialize sample videos if empty
        val videoCount = videoDao.getVideoCount()
        if (videoCount == 0) {
            insertLog("INFO", "Generating default 24/7 starter loop videos...", "PLAYLIST")
            val sampleInfos = SampleVideoGenerator.ensureDefaultSampleVideos(context)
            val videoEntities = sampleInfos.mapIndexed { index, info ->
                VideoEntity(
                    title = info.title,
                    uriString = info.file.absolutePath,
                    durationMs = info.durationMs,
                    resolution = info.resolution,
                    sortOrder = index,
                    isEnabled = true,
                    isDemoSample = true
                )
            }
            videoDao.insertVideos(videoEntities)
            insertLog("SUCCESS", "Added ${videoEntities.size} default starter loop videos to playlist!", "PLAYLIST")
        }
    }

    suspend fun getSettings(): StreamSettingsEntity {
        return settingsDao.getSettings() ?: StreamSettingsEntity()
    }

    suspend fun saveSettings(settings: StreamSettingsEntity) = withContext(Dispatchers.IO) {
        settingsDao.saveSettings(settings)
        insertLog("INFO", "Updated RTMP settings for ${settings.platformName}", "SYSTEM")
    }

    suspend fun addVideo(title: String, uriString: String, durationMs: Long, resolution: String) = withContext(Dispatchers.IO) {
        val currentCount = videoDao.getVideoCount()
        val video = VideoEntity(
            title = title,
            uriString = uriString,
            durationMs = durationMs,
            resolution = resolution,
            sortOrder = currentCount,
            isEnabled = true,
            isDemoSample = false
        )
        videoDao.insertVideo(video)
        insertLog("INFO", "Added new video to playlist: $title", "PLAYLIST")
    }

    suspend fun addAudio(title: String, uriString: String, durationMs: Long) = withContext(Dispatchers.IO) {
        val currentCount = videoDao.getVideoCount()
        val audioTrack = VideoEntity(
            title = title,
            uriString = uriString,
            durationMs = durationMs,
            resolution = "AUDIO",
            sortOrder = currentCount,
            isEnabled = true,
            isDemoSample = false,
            mediaType = "AUDIO"
        )
        videoDao.insertVideo(audioTrack)
        insertLog("INFO", "Added new audio track to playlist: $title", "PLAYLIST")
    }

    suspend fun addDemoSampleVideos() = withContext(Dispatchers.IO) {
        val sampleInfos = SampleVideoGenerator.ensureDefaultSampleVideos(context)
        val currentCount = videoDao.getVideoCount()
        val videoEntities = sampleInfos.mapIndexed { index, info ->
            VideoEntity(
                title = info.title,
                uriString = info.file.absolutePath,
                durationMs = info.durationMs,
                resolution = info.resolution,
                sortOrder = currentCount + index,
                isEnabled = true,
                isDemoSample = true,
                mediaType = if (info.title.contains("Lo-Fi")) "AUDIO" else "VIDEO"
            )
        }

        videoDao.insertVideos(videoEntities)
        insertLog("SUCCESS", "Added ${videoEntities.size} starter loop tracks to playlist", "PLAYLIST")
    }

    suspend fun toggleVideoEnabled(video: VideoEntity) = withContext(Dispatchers.IO) {
        val updated = video.copy(isEnabled = !video.isEnabled)
        videoDao.updateVideo(updated)
        insertLog("INFO", "Toggled '${video.title}' -> ${if (updated.isEnabled) "Enabled" else "Disabled"}", "PLAYLIST")
    }

    suspend fun deleteVideo(videoId: Long) = withContext(Dispatchers.IO) {
        videoDao.deleteVideoById(videoId)
        insertLog("INFO", "Removed video ID $videoId from playlist", "PLAYLIST")
    }

    suspend fun reorderVideos(videos: List<VideoEntity>) = withContext(Dispatchers.IO) {
        val reordered = videos.mapIndexed { index, video ->
            video.copy(sortOrder = index)
        }
        videoDao.insertVideos(reordered)
    }

    suspend fun getEnabledVideos(): List<VideoEntity> = withContext(Dispatchers.IO) {
        return@withContext videoDao.getEnabledVideos()
    }

    suspend fun insertLog(level: String, message: String, category: String = "SYSTEM") = withContext(Dispatchers.IO) {
        logDao.insertLog(
            StreamLogEntity(
                timestampMs = System.currentTimeMillis(),
                level = level,
                message = message,
                category = category
            )
        )
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        logDao.clearAllLogs()
    }
}
