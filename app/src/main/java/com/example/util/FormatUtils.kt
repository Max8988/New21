package com.example.util

import java.util.Locale

object FormatUtils {

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0) return "00:00"
        val totalSeconds = durationMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val hours = minutes / 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes % 60, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatUptimeSeconds(uptimeSeconds: Long): String {
        val days = uptimeSeconds / (24 * 3600)
        val hours = (uptimeSeconds % (24 * 3600)) / 3600
        val minutes = (uptimeSeconds % 3600) / 60
        val seconds = uptimeSeconds % 60
        return if (days > 0) {
            String.format(Locale.US, "%dd %02dh %02dm %02ds", days, hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02dh %02dm %02ds", hours, minutes, seconds)
        }
    }

    fun formatBitrate(kbps: Int): String {
        return if (kbps >= 1000) {
            String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)
        } else {
            "$kbps kbps"
        }
    }

    fun validateRtmpUrl(url: String): Pair<Boolean, String> {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return Pair(false, "URL cannot be empty")
        if (!trimmed.startsWith("rtmp://", ignoreCase = true) &&
            !trimmed.startsWith("rtmps://", ignoreCase = true)
        ) {
            return Pair(false, "URL must start with rtmp:// or rtmps://")
        }
        return Pair(true, "Valid RTMP URL")
    }

    fun parseRtmpEndpoint(rtmpUrl: String, streamKey: String): Pair<String, String> {
        val cleanUrl = rtmpUrl.trim()
        val cleanKey = streamKey.trim()
        
        val fullTargetUrl = if (cleanUrl.endsWith("/")) {
            "$cleanUrl$cleanKey"
        } else {
            "$cleanUrl/$cleanKey"
        }
        return Pair(cleanUrl, fullTargetUrl)
    }
}
