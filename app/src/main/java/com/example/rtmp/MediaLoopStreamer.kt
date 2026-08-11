package com.example.rtmp

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.example.data.db.StreamSettingsEntity
import com.example.data.db.VideoEntity
import com.example.util.UriUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class StreamStats(
    val isStreaming: Boolean = false,
    val currentVideoTitle: String = "No Active Video",
    val currentVideoIndex: Int = 0,
    val totalVideosInPlaylist: Int = 0,
    val bitrateKbps: Int = 0,
    val fps: Int = 0,
    val uptimeSeconds: Long = 0,
    val streamHealth: String = "OFFLINE", // EXCELLENT, GOOD, BUFFERING, RECONNECTING, OFFLINE
    val statusMessage: String = "Ready to start 24/7 Kick Stream",
    val reconnectCount: Int = 0
)

class MediaLoopStreamer(private val context: Context) {
    companion object {
        private const val TAG = "MediaLoopStreamer"
    }

    private val _stats = MutableStateFlow(StreamStats())
    val stats: StateFlow<StreamStats> = _stats.asStateFlow()

    private var streamingJob: Job? = null
    private var isRunning = false
    private var rtmpClient: RtmpClient? = null
    @Volatile private var forceNextTrack = false
    @Volatile private var targetTrackIndex: Int? = null

    private var globalTimestampMs = 0L
    private var startTimeMs = 0L
    private var totalBytesSentInWindow = 0L
    private var lastBitrateCalcTimeMs = 0L
    private var framesInWindow = 0

    fun startStreaming(
        scope: CoroutineScope,
        settings: StreamSettingsEntity,
        playlist: List<VideoEntity>,
        onLogMessage: (level: String, msg: String, cat: String) -> Unit
    ) {
        if (isRunning) return
        isRunning = true
        globalTimestampMs = 0L
        startTimeMs = System.currentTimeMillis()
        lastBitrateCalcTimeMs = System.currentTimeMillis()

        streamingJob = scope.launch(Dispatchers.IO) {
            onLogMessage("INFO", "Starting 24/7 Stream Engine to Kick: ${settings.rtmpUrl}", "RTMP")
            _stats.value = _stats.value.copy(
                isStreaming = true,
                streamHealth = "BUFFERING",
                statusMessage = "Connecting to Kick RTMP Server...",
                totalVideosInPlaylist = playlist.size
            )

            var activePlaylist = playlist.filter { it.isEnabled }
            if (activePlaylist.isEmpty()) {
                if (settings.streamMode == "STILL_IMAGE_AUDIO") {
                    onLogMessage("INFO", "Playlist empty: Starting Still Image 24/7 Radio Stream...", "PLAYLIST")
                    activePlaylist = listOf(
                        VideoEntity(
                            id = -1,
                            title = if (settings.customAudioName.isNotBlank()) settings.customAudioName else "24/7 Radio Live Stream",
                            uriString = "sample_lofi_radio",
                            durationMs = 60000L,
                            mediaType = "AUDIO",
                            isEnabled = true
                        )
                    )
                } else {
                    onLogMessage("WARN", "No enabled videos found in playlist. Waiting for videos...", "PLAYLIST")
                    _stats.value = _stats.value.copy(
                        streamHealth = "BUFFERING",
                        statusMessage = "Playlist is empty. Add videos to start stream."
                    )
                    isRunning = false
                    return@launch
                }
            }

            // Pre-render visual template fast
            ensureTrackRendered(activePlaylist[0], settings, onLogMessage)

            var currentVideoIndex = 0
            var reconnectAttempt = 0

            while (isActive && isRunning) {
                // Initialize or Re-establish RTMP client
                val client = RtmpClient()
                rtmpClient = client

                val connected = client.connectAndPublish(settings.rtmpUrl, settings.streamKey)
                if (!connected) {
                    reconnectAttempt++
                    onLogMessage("ERROR", "Connection to Kick failed (Attempt $reconnectAttempt)", "RECONNECT")
                    _stats.value = _stats.value.copy(
                        streamHealth = "RECONNECTING",
                        statusMessage = "Reconnecting to Kick in ${settings.reconnectDelaySeconds}s...",
                        reconnectCount = reconnectAttempt
                    )
                    if (settings.autoReconnect && reconnectAttempt <= settings.maxReconnectAttempts) {
                        delay(settings.reconnectDelaySeconds * 1000L)
                        continue
                    } else {
                        onLogMessage("ERROR", "Max reconnect attempts reached. Stopping stream.", "SYSTEM")
                        break
                    }
                }

                // Reset reconnect attempt counter on successful connect
                reconnectAttempt = 0
                client.sendMetaData(
                    width = settings.resolutionWidth,
                    height = settings.resolutionHeight,
                    fps = settings.targetFps,
                    videoBitrateKbps = settings.targetBitrateKbps
                )

                // Send AVC Sequence Header & AAC Sequence Header
                val defaultAvcSeqHeader = createAvcSequenceHeader(null, null)
                client.sendVideoData(defaultAvcSeqHeader, 0L, isKeyFrame = true)
                val defaultAacSeqHeader = createAacSequenceHeader()
                client.sendAudioData(defaultAacSeqHeader, 0L)

                onLogMessage("SUCCESS", "Live stream broadcast connected & published to Kick!", "RTMP")
                _stats.value = _stats.value.copy(
                    streamHealth = "EXCELLENT",
                    statusMessage = "Live 24/7 on Kick"
                )

                // Loop continuously through active playlist
                while (isActive && isRunning && client.isAlive()) {
                    if (targetTrackIndex != null) {
                        currentVideoIndex = (targetTrackIndex!! % activePlaylist.size)
                        targetTrackIndex = null
                    }
                    val currentVideo = activePlaylist[currentVideoIndex % activePlaylist.size]
                    _stats.value = _stats.value.copy(
                        currentVideoTitle = currentVideo.title,
                        currentVideoIndex = (currentVideoIndex % activePlaylist.size) + 1,
                        totalVideosInPlaylist = activePlaylist.size
                    )
                    onLogMessage("INFO", "Now Playing: ${currentVideo.title} [Track ${(currentVideoIndex % activePlaylist.size) + 1}/${activePlaylist.size}]", "PLAYLIST")

                    val success = streamVideoFile(
                        client = client,
                        video = currentVideo,
                        settings = settings,
                        targetFps = settings.targetFps,
                        onLogMessage = onLogMessage
                    )

                    if (!success) {
                        onLogMessage("WARN", "Video loop error or track end on '${currentVideo.title}'. Moving to next track...", "PLAYLIST")
                    }

                    // Advance to next video in playlist if target track was not explicitly set
                    if (targetTrackIndex == null) {
                        currentVideoIndex++
                        if (settings.loopMode == "SHUFFLE") {
                            currentVideoIndex = (0 until activePlaylist.size).random()
                        } else if (settings.loopMode == "LOOP_SINGLE" && !forceNextTrack) {
                            currentVideoIndex = Math.max(0, currentVideoIndex - 1)
                        }
                    }
                    forceNextTrack = false
                }

                client.close()
                if (isRunning && settings.autoReconnect) {
                    onLogMessage("WARN", "RTMP Stream connection lost. Reconnecting...", "RECONNECT")
                    delay(2000L)
                } else {
                    break
                }
            }

            stopStreamingInternal(onLogMessage)
        }
    }

    private suspend fun ensureTrackRendered(
        video: VideoEntity,
        settings: StreamSettingsEntity,
        onLogMessage: (String, String, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val needsStillImage = (video.mediaType == "AUDIO" || settings.streamMode == "STILL_IMAGE_AUDIO")
        if (!needsStillImage) return@withContext

        val renderDir = File(context.cacheDir, "still_audio_renders").apply { if (!exists()) mkdirs() }
        val safeKey = "tpl_v6_${settings.stillImageTheme}_${settings.stillImageUri.hashCode()}_${settings.showAudioNameOverlay}_${settings.audioNameStyle}_${settings.audioNamePosition}_${settings.audioNameScale}_${settings.customAudioName.hashCode()}_${settings.showEqualizerIcon}"
        val templateFile = File(renderDir, "$safeKey.mp4")

        if (!templateFile.exists() || templateFile.length() < 1024) {
            onLogMessage("INFO", "Pre-rendering 10s visual template for theme '${settings.stillImageTheme}'...", "RENDER")
            try {
                com.example.util.SampleVideoGenerator.renderAudioWithStillImageMp4(
                    context = context,
                    outputFile = templateFile,
                    title = if (settings.customAudioName.isNotBlank()) settings.customAudioName else video.title,
                    audioUriString = null,
                    stillImageUriString = settings.stillImageUri,
                    theme = settings.stillImageTheme,
                    durationSeconds = 10,
                    settings = settings
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Error pre-rendering MP4 visual template", e)
            }
        }
    }

    private suspend fun streamVideoFile(
        client: RtmpClient,
        video: VideoEntity,
        settings: StreamSettingsEntity,
        targetFps: Int,
        onLogMessage: (String, String, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val needsStillImage = (video.mediaType == "AUDIO" || settings.streamMode == "STILL_IMAGE_AUDIO")

        if (needsStillImage) {
            val success = streamStillImageAudioLoop(client, video, settings, targetFps, onLogMessage)
            if (success) return@withContext true
        }

        var success = streamVideoFileInternal(client, video.uriString, video.title, targetFps, onLogMessage)
        if (!success) {
            onLogMessage("WARN", "File streaming failed for '${video.title}'. Streaming live fallback...", "STREAM")
            return@withContext streamSyntheticFallback(client, video.title, targetFps)
        }

        return@withContext success
    }

    private suspend fun streamStillImageAudioLoop(
        client: RtmpClient,
        video: VideoEntity,
        settings: StreamSettingsEntity,
        targetFps: Int,
        onLogMessage: (String, String, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        onLogMessage("INFO", "Starting Still Image + Music broadcast for '${video.title}'...", "STREAM")

        val renderDir = File(context.cacheDir, "still_audio_renders").apply { if (!exists()) mkdirs() }
        val safeKey = "tpl_v6_${settings.stillImageTheme}_${settings.stillImageUri.hashCode()}_${settings.showAudioNameOverlay}_${settings.audioNameStyle}_${settings.audioNamePosition}_${settings.audioNameScale}_${settings.customAudioName.hashCode()}_${settings.showEqualizerIcon}"
        val templateFile = File(renderDir, "$safeKey.mp4")

        if (!templateFile.exists() || templateFile.length() < 1024) {
            onLogMessage("INFO", "Generating instant visual template for theme '${settings.stillImageTheme}'...", "RENDER")
            try {
                com.example.util.SampleVideoGenerator.renderAudioWithStillImageMp4(
                    context = context,
                    outputFile = templateFile,
                    title = if (settings.customAudioName.isNotBlank()) settings.customAudioName else video.title,
                    audioUriString = null,
                    stillImageUriString = settings.stillImageUri,
                    theme = settings.stillImageTheme,
                    durationSeconds = 10,
                    settings = settings
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Error rendering visual template MP4", e)
            }
        }

        if (!templateFile.exists() || templateFile.length() < 1024) {
            onLogMessage("WARN", "Visual template missing. Falling back to internal stream...", "STREAM")
            return@withContext streamVideoFileInternal(client, video.uriString, video.title, targetFps, onLogMessage)
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        try {
            videoExtractor.setDataSource(templateFile.absolutePath)
            var templateVideoTrackIdx = -1
            for (i in 0 until videoExtractor.trackCount) {
                val format = videoExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    templateVideoTrackIdx = i
                    break
                }
            }
            if (templateVideoTrackIdx < 0) {
                return@withContext streamVideoFileInternal(client, templateFile.absolutePath, video.title, targetFps, onLogMessage)
            }

            val videoFormat = videoExtractor.getTrackFormat(templateVideoTrackIdx)
            var sps: ByteArray? = null
            var pps: ByteArray? = null
            try {
                if (videoFormat.containsKey("csd-0")) {
                    val buf = videoFormat.getByteBuffer("csd-0")
                    if (buf != null) { sps = ByteArray(buf.remaining()); buf.get(sps); buf.rewind() }
                }
                if (videoFormat.containsKey("csd-1")) {
                    val buf = videoFormat.getByteBuffer("csd-1")
                    if (buf != null) { pps = ByteArray(buf.remaining()); buf.get(pps); buf.rewind() }
                }
            } catch (e: Exception) {}

            val avcSeqHeader = createAvcSequenceHeader(sps, pps)
            client.sendVideoData(avcSeqHeader, globalTimestampMs, isKeyFrame = true)
            videoExtractor.selectTrack(templateVideoTrackIdx)

            var hasRealAudio = false
            var audioTrackIdx = -1
            var isAudioAac = false
            var audioCsd0: ByteArray? = null
            var audioSampleRate = 44100
            var audioChannelCount = 2

            if (!video.uriString.startsWith("sample_")) {
                try {
                    val uri = Uri.parse(video.uriString)
                    if (uri.scheme == "file" || uri.scheme == null) {
                        audioExtractor.setDataSource(uri.path ?: video.uriString)
                    } else {
                        var loaded = false
                        try {
                            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                                audioExtractor.setDataSource(pfd.fileDescriptor)
                                loaded = true
                            }
                        } catch (e: Exception) {}
                        if (!loaded) {
                            try {
                                val localPath = UriUtils.copyUriToInternalFile(context, uri, "audio_stream")
                                audioExtractor.setDataSource(localPath)
                                loaded = true
                            } catch (e: Exception) {}
                        }
                        if (!loaded) {
                            try {
                                audioExtractor.setDataSource(context, uri, null)
                                loaded = true
                            } catch (e: Exception) {}
                        }
                    }

                    for (i in 0 until audioExtractor.trackCount) {
                        val format = audioExtractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) {
                            audioTrackIdx = i
                            isAudioAac = mime.contains("aac", ignoreCase = true) || mime.contains("mp4a", ignoreCase = true)
                            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                audioSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                audioChannelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            if (format.containsKey("csd-0")) {
                                val buf = format.getByteBuffer("csd-0")
                                if (buf != null) {
                                    audioCsd0 = ByteArray(buf.remaining())
                                    buf.get(audioCsd0)
                                    buf.rewind()
                                }
                            }
                            if (audioCsd0 == null || audioCsd0.size !in 2..5) {
                                audioCsd0 = buildAudioSpecificConfig(audioSampleRate, audioChannelCount)
                            }
                            break
                        }
                    }
                    if (audioTrackIdx >= 0 && isAudioAac) {
                        audioExtractor.selectTrack(audioTrackIdx)
                        hasRealAudio = true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not open audio track directly from ${video.uriString}: ${e.message}")
                }
            }

            val aacSeqHeader = createAacSequenceHeader(audioCsd0, audioSampleRate, audioChannelCount)
            client.sendAudioData(aacSeqHeader, globalTimestampMs)

            if (!hasRealAudio) {
                onLogMessage("INFO", "Streaming processed audio template for '${video.title}'...", "STREAM")
                return@withContext streamVideoFileInternal(client, templateFile.absolutePath, video.title, targetFps, onLogMessage)
            }

            val startRealTimeMs = System.currentTimeMillis()
            val trackStartTimestampMs = globalTimestampMs

            var videoLoopOffsetMs = 0L
            var lastVideoPtsMs = 0L
            var lastAudioPtsMs = 0L
            var audioStartPtsUs = -1L

            var isAudioEos = false
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val targetLeadMs = 1000L

            while (isRunning && client.isAlive() && !isAudioEos) {
                if (forceNextTrack || targetTrackIndex != null) {
                    onLogMessage("INFO", "Track switch requested. Interrupted current track.", "PLAYLIST")
                    break
                }

                val rawAudioUs = audioExtractor.sampleTime
                if (rawAudioUs >= 0 && audioStartPtsUs < 0) {
                    audioStartPtsUs = rawAudioUs
                }
                val nextAudioPtsMs = if (rawAudioUs >= 0) Math.max(0L, (rawAudioUs - Math.max(0L, audioStartPtsUs)) / 1000L) else Long.MAX_VALUE
                val nextVideoPtsMs = videoLoopOffsetMs + (Math.max(0L, videoExtractor.sampleTime) / 1000L)

                if (nextVideoPtsMs <= nextAudioPtsMs && nextVideoPtsMs != Long.MAX_VALUE) {
                    val sampleTimeUs = videoExtractor.sampleTime
                    if (sampleTimeUs < 0) {
                        videoLoopOffsetMs += 10000L
                        videoExtractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    } else {
                        buffer.clear()
                        val sampleSize = videoExtractor.readSampleData(buffer, 0)
                        if (sampleSize > 0) {
                            val sampleBytes = ByteArray(sampleSize)
                            buffer.get(sampleBytes, 0, sampleSize)

                            val flags = videoExtractor.sampleFlags
                            val isKeyFrame = (flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            val avccBytes = formatToAvcc(sampleBytes)
                            val flvVideoTag = createFlvVideoTag(avccBytes, isKeyFrame)

                            val frameTimestampMs = trackStartTimestampMs + nextVideoPtsMs
                            globalTimestampMs = Math.max(globalTimestampMs, frameTimestampMs)

                            val sent = client.sendVideoData(flvVideoTag, frameTimestampMs, isKeyFrame)
                            if (!sent) break
                            lastVideoPtsMs = nextVideoPtsMs
                            updateStats(sampleSize)
                        }
                        videoExtractor.advance()
                    }
                } else {
                    val audioSampleTimeUs = audioExtractor.sampleTime
                    if (audioSampleTimeUs < 0) {
                        isAudioEos = true
                        onLogMessage("INFO", "Track '${video.title}' completed.", "PLAYLIST")
                        break
                    }

                    buffer.clear()
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize > 0) {
                        val sampleBytes = ByteArray(sampleSize)
                        buffer.get(sampleBytes, 0, sampleSize)

                        val rawAacBytes = stripAdtsHeader(sampleBytes)
                        val flvAudioTag = byteArrayOf(0xAF.toByte(), 0x01.toByte()) + rawAacBytes

                        val frameTimestampMs = trackStartTimestampMs + nextAudioPtsMs
                        globalTimestampMs = Math.max(globalTimestampMs, frameTimestampMs)

                        val sent = client.sendAudioData(flvAudioTag, frameTimestampMs)
                        if (!sent) break
                        lastAudioPtsMs = nextAudioPtsMs
                        updateStats(sampleSize)
                    }
                    audioExtractor.advance()
                }

                val currentPtsMs = Math.max(lastVideoPtsMs, lastAudioPtsMs)
                var elapsedRealTimeMs = System.currentTimeMillis() - startRealTimeMs
                var sleepMs = (currentPtsMs - targetLeadMs) - elapsedRealTimeMs
                while (sleepMs > 0 && isRunning && client.isAlive() && !forceNextTrack && targetTrackIndex == null) {
                    val waitChunkMs = Math.min(50L, sleepMs)
                    delay(waitChunkMs)
                    elapsedRealTimeMs = System.currentTimeMillis() - startRealTimeMs
                    sleepMs = (currentPtsMs - targetLeadMs) - elapsedRealTimeMs
                }
            }

            return@withContext true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Error in streamStillImageAudioLoop for ${video.title}", e)
            return@withContext false
        } finally {
            try { videoExtractor.release() } catch (e: Exception) {}
            try { audioExtractor.release() } catch (e: Exception) {}
        }
    }

    private suspend fun streamVideoFileInternal(
        client: RtmpClient,
        uriString: String,
        title: String,
        targetFps: Int,
        onLogMessage: (String, String, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        onLogMessage("INFO", "Opening media stream for '$title'...", "STREAM")

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()

        try {
            val uri = Uri.parse(uriString)
            fun setExtractorSource(extractor: MediaExtractor): Boolean {
                if (uri.scheme == "file" || uri.scheme == null) {
                    extractor.setDataSource(uri.path ?: uriString)
                    return true
                } else {
                    var loaded = false
                    try {
                        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            extractor.setDataSource(pfd.fileDescriptor)
                            loaded = true
                        }
                    } catch (e: Exception) {}
                    if (!loaded) {
                        try {
                            val localPath = UriUtils.copyUriToInternalFile(context, uri, "media_source")
                            val localUri = Uri.parse(localPath)
                            extractor.setDataSource(localUri.path ?: localPath)
                            loaded = true
                        } catch (e: Exception) {}
                    }
                    if (!loaded) {
                        try {
                            extractor.setDataSource(context, uri, null)
                            loaded = true
                        } catch (e: Exception) {}
                    }
                    return loaded
                }
            }

            if (!setExtractorSource(videoExtractor) || !setExtractorSource(audioExtractor)) {
                onLogMessage("ERROR", "Failed to access media source for '$title'", "STREAM")
                return@withContext false
            }

            var videoTrackIndex = -1
            var audioTrackIndex = -1

            for (i in 0 until videoExtractor.trackCount) {
                val format = videoExtractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") && videoTrackIndex < 0) {
                    videoTrackIndex = i
                } else if (mime.startsWith("audio/") && audioTrackIndex < 0) {
                    audioTrackIndex = i
                }
            }

            if (videoTrackIndex < 0) {
                onLogMessage("WARN", "No video track found in '$title'", "STREAM")
                return@withContext false
            }

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIndex)
            var sps: ByteArray? = null
            var pps: ByteArray? = null
            try {
                if (videoFormat.containsKey("csd-0")) {
                    val buf = videoFormat.getByteBuffer("csd-0")
                    if (buf != null) { sps = ByteArray(buf.remaining()); buf.get(sps); buf.rewind() }
                }
                if (videoFormat.containsKey("csd-1")) {
                    val buf = videoFormat.getByteBuffer("csd-1")
                    if (buf != null) { pps = ByteArray(buf.remaining()); buf.get(pps); buf.rewind() }
                }
            } catch (e: Exception) {}

            var audioCsd0: ByteArray? = null
            var isAudioAac = false
            var audioSampleRate = 44100
            var audioChannelCount = 2
            if (audioTrackIndex >= 0) {
                try {
                    val audioFormat = audioExtractor.getTrackFormat(audioTrackIndex)
                    val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: ""
                    isAudioAac = mime.contains("aac", ignoreCase = true) || mime.contains("mp4a", ignoreCase = true)
                    if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        audioSampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        audioChannelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (audioFormat.containsKey("csd-0")) {
                        val buf = audioFormat.getByteBuffer("csd-0")
                        if (buf != null) { audioCsd0 = ByteArray(buf.remaining()); buf.get(audioCsd0); buf.rewind() }
                    }
                    if (audioCsd0 == null || audioCsd0.size !in 2..5) {
                        audioCsd0 = buildAudioSpecificConfig(audioSampleRate, audioChannelCount)
                    }
                } catch (e: Exception) {}
            }

            // Send sequence headers
            val avcSeqHeader = createAvcSequenceHeader(sps, pps)
            client.sendVideoData(avcSeqHeader, globalTimestampMs, isKeyFrame = true)

            val aacSeqHeader = createAacSequenceHeader(audioCsd0, audioSampleRate, audioChannelCount)
            client.sendAudioData(aacSeqHeader, globalTimestampMs)

            videoExtractor.selectTrack(videoTrackIndex)
            val hasAudio = audioTrackIndex >= 0 && isAudioAac
            if (hasAudio) {
                audioExtractor.selectTrack(audioTrackIndex)
            }

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val trackStartTimestampMs = globalTimestampMs
            val startRealTimeMs = System.currentTimeMillis()

            var videoStartPtsUs = -1L
            var audioStartPtsUs = -1L
            var lastAudioTimestampMs = globalTimestampMs

            var isVideoEos = false
            var isAudioEos = !hasAudio

            val targetLeadMs = 1000L

            while (isRunning && client.isAlive() && (!isVideoEos || !isAudioEos)) {
                if (forceNextTrack || targetTrackIndex != null) {
                    onLogMessage("INFO", "Track switch triggered. Interrupted current track.", "PLAYLIST")
                    break
                }

                val nextVideoUs = if (!isVideoEos) videoExtractor.sampleTime else -1L
                if (!isVideoEos && nextVideoUs < 0) isVideoEos = true

                val nextAudioUs = if (!isAudioEos && hasAudio) audioExtractor.sampleTime else -1L
                if (!isAudioEos && hasAudio && nextAudioUs < 0) isAudioEos = true

                if (isVideoEos && isAudioEos) break

                if (videoStartPtsUs < 0 && nextVideoUs >= 0) videoStartPtsUs = nextVideoUs
                if (audioStartPtsUs < 0 && nextAudioUs >= 0) audioStartPtsUs = nextAudioUs

                val nextVideoPtsMs = if (!isVideoEos && nextVideoUs >= 0) Math.max(0L, (nextVideoUs - videoStartPtsUs) / 1000L) else Long.MAX_VALUE
                val nextAudioPtsMs = if (!isAudioEos && nextAudioUs >= 0) Math.max(0L, (nextAudioUs - audioStartPtsUs) / 1000L) else Long.MAX_VALUE

                val processVideo = !isVideoEos && nextVideoPtsMs <= nextAudioPtsMs

                if (processVideo) {
                    val frameTimestampMs = trackStartTimestampMs + nextVideoPtsMs
                    globalTimestampMs = Math.max(globalTimestampMs, frameTimestampMs)

                    buffer.clear()
                    val sampleSize = videoExtractor.readSampleData(buffer, 0)
                    if (sampleSize > 0) {
                        val sampleBytes = ByteArray(sampleSize)
                        buffer.get(sampleBytes, 0, sampleSize)

                        val flags = videoExtractor.sampleFlags
                        val isKeyFrame = (flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0

                        val avccBytes = formatToAvcc(sampleBytes)
                        val flvVideoTag = createFlvVideoTag(avccBytes, isKeyFrame)

                        val sent = client.sendVideoData(flvVideoTag, frameTimestampMs, isKeyFrame)
                        if (!sent) break
                        updateStats(sampleSize)
                    }
                    videoExtractor.advance()

                    // If video file has no audio track, send silent AAC frames to keep player alive
                    if (!hasAudio) {
                        val targetAudioPts = if (lastAudioTimestampMs < trackStartTimestampMs) frameTimestampMs else lastAudioTimestampMs + 23L
                        if (targetAudioPts <= frameTimestampMs) {
                            val silentTag = createSilentAacAudioTag()
                            client.sendAudioData(silentTag, targetAudioPts)
                            lastAudioTimestampMs = targetAudioPts
                        }
                    }
                } else {
                    buffer.clear()
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize > 0) {
                        val sampleBytes = ByteArray(sampleSize)
                        buffer.get(sampleBytes, 0, sampleSize)

                        val rawAacBytes = stripAdtsHeader(sampleBytes)
                        val flvAudioTag = byteArrayOf(0xAF.toByte(), 0x01.toByte()) + rawAacBytes

                        val frameTimestampMs = trackStartTimestampMs + nextAudioPtsMs
                        globalTimestampMs = Math.max(globalTimestampMs, frameTimestampMs)

                        val sent = client.sendAudioData(flvAudioTag, frameTimestampMs)
                        if (!sent) break
                        lastAudioTimestampMs = frameTimestampMs
                        updateStats(sampleSize)
                    }
                    audioExtractor.advance()
                }

                val minPtsMs = Math.min(
                    if (!isVideoEos) nextVideoPtsMs else Long.MAX_VALUE,
                    if (!isAudioEos) nextAudioPtsMs else Long.MAX_VALUE
                )

                if (minPtsMs != Long.MAX_VALUE) {
                    var elapsedRealMs = System.currentTimeMillis() - startRealTimeMs
                    var sleepMs = (minPtsMs - targetLeadMs) - elapsedRealMs
                    while (sleepMs > 0 && isRunning && client.isAlive() && !forceNextTrack && targetTrackIndex == null) {
                        val waitChunkMs = Math.min(50L, sleepMs)
                        delay(waitChunkMs)
                        elapsedRealMs = System.currentTimeMillis() - startRealTimeMs
                        sleepMs = (minPtsMs - targetLeadMs) - elapsedRealMs
                    }
                }
            }
            return@withContext true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Error in streamVideoFileInternal for $title", e)
            return@withContext false
        } finally {
            try { videoExtractor.release() } catch (e: Exception) {}
            try { audioExtractor.release() } catch (e: Exception) {}
        }
    }

    private suspend fun streamSyntheticFallback(
        client: RtmpClient,
        title: String,
        targetFps: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val durationMs = 10000L
        val frameIntervalMs = 1000L / targetFps
        val totalFrames = (durationMs / frameIntervalMs).toInt()
        val startRealTimeMs = System.currentTimeMillis()
        val targetLeadMs = 1000L

        for (i in 0 until totalFrames) {
            if (!isRunning || !client.isAlive()) break

            val relativePtsMs = i * frameIntervalMs
            val frameTimestampMs = globalTimestampMs + relativePtsMs

            // Send synthetic FLV video frame
            val dummyFrame = createSyntheticFlvTag(i % 30 == 0)
            client.sendVideoData(dummyFrame, frameTimestampMs, i % 30 == 0)

            // Send silent AAC audio frame
            val silentTag = createSilentAacAudioTag()
            client.sendAudioData(silentTag, frameTimestampMs)

            updateStats(dummyFrame.size + silentTag.size)

            var elapsedRealMs = System.currentTimeMillis() - startRealTimeMs
            var sleepMs = (relativePtsMs - targetLeadMs) - elapsedRealMs
            while (sleepMs > 0 && isRunning && client.isAlive()) {
                val waitChunkMs = Math.min(50L, sleepMs)
                delay(waitChunkMs)
                elapsedRealMs = System.currentTimeMillis() - startRealTimeMs
                sleepMs = (relativePtsMs - targetLeadMs) - elapsedRealMs
            }
        }
        globalTimestampMs += durationMs
        return@withContext true
    }

    private fun stripStartCode(data: ByteArray?): ByteArray? {
        if (data == null || data.isEmpty()) return null
        var offset = 0
        if (data.size >= 4 && data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 0.toByte() && data[3] == 1.toByte()) {
            offset = 4
        } else if (data.size >= 3 && data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 1.toByte()) {
            offset = 3
        }
        return if (offset > 0) data.copyOfRange(offset, data.size) else data
    }

    private fun extractSpsPpsFromCsd(csd0: ByteArray?, csd1: ByteArray?): Pair<ByteArray?, ByteArray?> {
        var foundSps: ByteArray? = null
        var foundPps: ByteArray? = null

        val allNalus = mutableListOf<ByteArray>()
        if (csd0 != null) allNalus.addAll(splitAnnexBNalus(csd0))
        if (csd1 != null) allNalus.addAll(splitAnnexBNalus(csd1))

        for (nalu in allNalus) {
            if (nalu.isNotEmpty()) {
                val type = (nalu[0].toInt() and 0x1F)
                if (type == 7 && foundSps == null) foundSps = nalu
                if (type == 8 && foundPps == null) foundPps = nalu
            }
        }

        val sps = foundSps ?: stripStartCode(csd0)
        val pps = foundPps ?: stripStartCode(csd1)

        return Pair(sps, pps)
    }

    private fun splitAnnexBNalus(data: ByteArray?): List<ByteArray> {
        if (data == null || data.isEmpty()) return emptyList()
        val list = mutableListOf<ByteArray>()
        var i = 0
        var lastStart = -1

        while (i < data.size) {
            var startCodeLen = 0
            if (i + 3 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
                startCodeLen = 4
            } else if (i + 2 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) {
                startCodeLen = 3
            }

            if (startCodeLen > 0) {
                if (lastStart >= 0) {
                    list.add(data.copyOfRange(lastStart, i))
                }
                i += startCodeLen
                lastStart = i
            } else {
                i++
            }
        }
        if (lastStart >= 0 && lastStart < data.size) {
            list.add(data.copyOfRange(lastStart, data.size))
        }
        return list
    }

    private fun createAvcSequenceHeader(rawSps: ByteArray?, rawPps: ByteArray?): ByteArray {
        val defaultSps = byteArrayOf(
            0x67.toByte(), 0x42.toByte(), 0x00.toByte(), 0x28.toByte(),
            0x96.toByte(), 0x35.toByte(), 0x40.toByte(), 0xF0.toByte(),
            0x04.toByte(), 0x4F.toByte(), 0xCB.toByte(), 0x37.toByte(),
            0x01.toByte(), 0x01.toByte(), 0x01.toByte(), 0x40.toByte()
        )
        val defaultPps = byteArrayOf(0x68.toByte(), 0xCE.toByte(), 0x38.toByte(), 0x80.toByte())

        val (sps, pps) = extractSpsPpsFromCsd(rawSps, rawPps)

        val activeSps = if (sps != null && sps.isNotEmpty()) sps else defaultSps
        val activePps = if (pps != null && pps.isNotEmpty()) pps else defaultPps

        val bos = java.io.ByteArrayOutputStream()
        bos.write(0x17) // Keyframe (1) + AVC (7)
        bos.write(0)    // AVCPacketType = 0 (Sequence Header)
        bos.write(0)    // Composition time = 0
        bos.write(0)
        bos.write(0)

        // AVCDecoderConfigurationRecord
        bos.write(1) // ConfigurationVersion
        val profile = if (activeSps.size > 1) activeSps[1].toInt() else 0x42
        val compat = if (activeSps.size > 2) activeSps[2].toInt() else 0x00
        val level = if (activeSps.size > 3) activeSps[3].toInt() else 0x28
        bos.write(profile)
        bos.write(compat)
        bos.write(level)
        bos.write(0xFF) // NALUnitLengthMinusOne (3 -> 4 bytes)
        bos.write(0xE1) // numOfSequenceParameterSets = 1

        bos.write((activeSps.size shr 8) and 0xFF)
        bos.write(activeSps.size and 0xFF)
        bos.write(activeSps)

        bos.write(1) // numOfPictureParameterSets = 1
        bos.write((activePps.size shr 8) and 0xFF)
        bos.write(activePps.size and 0xFF)
        bos.write(activePps)

        return bos.toByteArray()
    }

    private fun buildAudioSpecificConfig(sampleRate: Int, channelCount: Int): ByteArray {
        val sampleRateIndex = when (sampleRate) {
            96000 -> 0
            88200 -> 1
            64000 -> 2
            48000 -> 3
            44100 -> 4
            32000 -> 5
            24000 -> 6
            22050 -> 7
            16000 -> 8
            12000 -> 9
            11025 -> 10
            8000 -> 11
            7350 -> 12
            else -> 4 // Default 44100 Hz
        }
        val channels = if (channelCount in 1..7) channelCount else 2
        val objectType = 2 // AAC-LC
        val byte1 = ((objectType shl 3) or (sampleRateIndex ushr 1)).toByte()
        val byte2 = (((sampleRateIndex and 0x01) shl 7) or (channels shl 3)).toByte()
        return byteArrayOf(byte1, byte2)
    }

    private fun createAacSequenceHeader(
        audioCsd0: ByteArray? = null,
        sampleRate: Int = 44100,
        channelCount: Int = 2
    ): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        bos.write(0xAF) // AAC, 44kHz sound format header for FLV
        bos.write(0x00) // AAC Sequence Header
        if (audioCsd0 != null && audioCsd0.size in 2..5) {
            bos.write(audioCsd0)
        } else {
            val asc = buildAudioSpecificConfig(sampleRate, channelCount)
            bos.write(asc)
        }
        return bos.toByteArray()
    }

    private fun stripAdtsHeader(data: ByteArray): ByteArray {
        // Strip ADTS header if present (starts with 0xFF 0xF0..0xFF 0xF9)
        if (data.size >= 7 && (data[0].toInt() and 0xFF) == 0xFF && (data[1].toInt() and 0xF6) == 0xF0) {
            val protectionAbsent = data[1].toInt() and 0x01
            val headerLen = if (protectionAbsent == 1) 7 else 9
            if (data.size > headerLen) {
                return data.copyOfRange(headerLen, data.size)
            }
        }
        return data
    }

    private fun createSilentAacAudioTag(): ByteArray {
        val silentAacPayload = byteArrayOf(0x01.toByte(), 0x40.toByte(), 0x20.toByte(), 0x06.toByte(), 0x4F.toByte(), 0xDE.toByte(), 0x00.toByte())
        return byteArrayOf(0xAF.toByte(), 0x01.toByte()) + silentAacPayload
    }

    private fun formatToAvcc(data: ByteArray): ByteArray {
        if (data.size < 4) return data
        val isAnnexB = (data[0] == 0.toByte() && data[1] == 0.toByte() &&
                ((data[2] == 0.toByte() && data[3] == 1.toByte()) || data[2] == 1.toByte()))

        if (!isAnnexB) {
            val len = ((data[0].toInt() and 0xFF) shl 24) or
                    ((data[1].toInt() and 0xFF) shl 16) or
                    ((data[2].toInt() and 0xFF) shl 8) or
                    (data[3].toInt() and 0xFF)
            if (len > 0 && len + 4 <= data.size) {
                return data
            }
        }

        val bos = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < data.size) {
            var startCodeLen = 0
            if (i + 3 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
                startCodeLen = 4
            } else if (i + 2 < data.size && data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) {
                startCodeLen = 3
            }

            if (startCodeLen > 0) {
                i += startCodeLen
                var next = i
                while (next < data.size) {
                    if (next + 3 < data.size && data[next] == 0.toByte() && data[next + 1] == 0.toByte() && data[next + 2] == 0.toByte() && data[next + 3] == 1.toByte()) break
                    if (next + 2 < data.size && data[next] == 0.toByte() && data[next + 1] == 0.toByte() && data[next + 2] == 1.toByte()) break
                    next++
                }
                val naluLen = next - i
                if (naluLen > 0) {
                    bos.write((naluLen shr 24) and 0xFF)
                    bos.write((naluLen shr 16) and 0xFF)
                    bos.write((naluLen shr 8) and 0xFF)
                    bos.write(naluLen and 0xFF)
                    bos.write(data, i, naluLen)
                }
                i = next
            } else {
                val remaining = data.size - i
                bos.write((remaining shr 24) and 0xFF)
                bos.write((remaining shr 16) and 0xFF)
                bos.write((remaining shr 8) and 0xFF)
                bos.write(remaining and 0xFF)
                bos.write(data, i, remaining)
                break
            }
        }
        return bos.toByteArray()
    }

    private fun createFlvVideoTag(avccData: ByteArray, isKeyFrame: Boolean): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        val frameType = if (isKeyFrame) 1 else 2 // 1: keyframe, 2: inter frame
        val codecId = 7 // AVC / H.264
        bos.write((frameType shl 4) or codecId)
        bos.write(1) // AVC NALU
        bos.write(0) // Composition time offset 0
        bos.write(0)
        bos.write(0)
        bos.write(avccData)
        return bos.toByteArray()
    }

    private fun createSyntheticFlvTag(isKeyFrame: Boolean): ByteArray {
        val naluPayload = ByteArray(256)
        naluPayload[0] = if (isKeyFrame) 0x65.toByte() else 0x41.toByte()

        val avccBos = java.io.ByteArrayOutputStream()
        avccBos.write(0)
        avccBos.write(0)
        avccBos.write(1)
        avccBos.write(0) // Length 256
        avccBos.write(naluPayload)

        return createFlvVideoTag(avccBos.toByteArray(), isKeyFrame)
    }

    private fun updateStats(bytesSent: Int) {
        totalBytesSentInWindow += bytesSent
        framesInWindow++

        val now = System.currentTimeMillis()
        val elapsed = now - lastBitrateCalcTimeMs
        if (elapsed >= 1000) {
            val calcBitrateKbps = ((totalBytesSentInWindow * 8) / elapsed).toInt()
            val calcFps = ((framesInWindow * 1000L) / elapsed).toInt()
            val uptimeSec = (now - startTimeMs) / 1000L

            _stats.value = _stats.value.copy(
                bitrateKbps = calcBitrateKbps,
                fps = calcFps,
                uptimeSeconds = uptimeSec,
                streamHealth = if (calcBitrateKbps > 500) "EXCELLENT" else "GOOD"
            )

            totalBytesSentInWindow = 0
            framesInWindow = 0
            lastBitrateCalcTimeMs = now
        }
    }

    fun stopStreaming(onLogMessage: (String, String, String) -> Unit) {
        isRunning = false
        streamingJob?.cancel()
        streamingJob = null
        stopStreamingInternal(onLogMessage)
    }

    private fun stopStreamingInternal(onLogMessage: (String, String, String) -> Unit) {
        rtmpClient?.close()
        rtmpClient = null
        isRunning = false

        onLogMessage("INFO", "24/7 Kick Live Stream stopped", "SYSTEM")
        _stats.value = _stats.value.copy(
            isStreaming = false,
            streamHealth = "OFFLINE",
            statusMessage = "Stream Stopped",
            bitrateKbps = 0,
            fps = 0
        )
    }

    fun skipCurrentVideo() {
        forceNextTrack = true
        globalTimestampMs += 500
    }

    fun jumpToTrackIndex(index: Int) {
        targetTrackIndex = index
        forceNextTrack = true
        globalTimestampMs += 500
    }
}
