package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stream_settings")
data class StreamSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val platformName: String = "Kick.com",
    val rtmpUrl: String = "rtmps://fa723fc1b171.global-contribute.live-video.net/app/",
    val streamKey: String = "sk_us-west-2_IWx0cC6UXNw3_pL6szDqokkELfAb3yhKG8ImLDb4D18",
    val resolutionWidth: Int = 1920,
    val resolutionHeight: Int = 1080,
    val targetBitrateKbps: Int = 4500,
    val targetFps: Int = 30,
    val audioBitrateKbps: Int = 128,
    val autoReconnect: Boolean = true,
    val reconnectDelaySeconds: Int = 5,
    val maxReconnectAttempts: Int = 10,
    val loopMode: String = "LOOP_ALL", // LOOP_ALL, LOOP_SINGLE, SHUFFLE
    val saveLocalCopy: Boolean = false,
    val streamMode: String = "VIDEO_PLAYLIST", // VIDEO_PLAYLIST, STILL_IMAGE_AUDIO
    val stillImageUri: String = "",
    val stillImageTheme: String = "LOFI_CHILL", // LOFI_CHILL, CYBERPUNK, RETRO_RADIO, SUNSET_LOUNGE
    val showAudioNameOverlay: Boolean = true,
    val customAudioName: String = "",
    val audioNamePosition: String = "BOTTOM_LEFT", // BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT, TOP_LEFT, TOP_CENTER, TOP_RIGHT
    val audioNameStyle: String = "GLASS_BLUR", // GLASS_BLUR, SOLID_PILL, NEON_CYBER, MINIMAL_OUTLINE, GRADIENT_LOFI
    val audioNameScale: String = "MEDIUM", // SMALL, MEDIUM, LARGE
    val showEqualizerIcon: Boolean = true,
    val appThemeMode: String = "DARK" // DARK, LIGHT, SYSTEM
)
