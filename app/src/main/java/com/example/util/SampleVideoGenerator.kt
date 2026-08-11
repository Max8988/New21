package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object SampleVideoGenerator {
    private const val TAG = "SampleVideoGenerator"

    data class SampleInfo(
        val file: File,
        val title: String,
        val durationMs: Long,
        val resolution: String
    )

    suspend fun ensureDefaultSampleVideos(context: Context): List<SampleInfo> = withContext(Dispatchers.IO) {
        val samplesDir = File(context.filesDir, "samples").apply { if (!exists()) mkdirs() }
        val sampleList = mutableListOf<SampleInfo>()

        val sampleConfigs = listOf(
            Triple("kick_247_synthwave.mp4", "24/7 Kick Stream Synthwave Loop", Color.parseColor("#0B0E14")),
            Triple("kick_gaming_highlights.mp4", "Gaming Highlights Stream Loop", Color.parseColor("#121824")),
            Triple("kick_ambient_lofi.mp4", "Cyberpunk Chill Ambient 24/7", Color.parseColor("#180B24")),
            Triple("kick_lofi_radio.mp4", "Lo-Fi Radio 24/7 Chill Beat", Color.parseColor("#12002A"))
        )

        sampleConfigs.forEachIndexed { index, (fileName, title, bgColor) ->
            val videoFile = File(samplesDir, fileName)
            if (!videoFile.exists() || videoFile.length() < 1024) {
                try {
                    createMp4Video(
                        outputFile = videoFile,
                        title = title,
                        bgColor = bgColor,
                        accentIndex = index,
                        durationSeconds = 10
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to create sample video $fileName", e)
                }
            }
            if (videoFile.exists() && videoFile.length() > 0) {
                sampleList.add(
                    SampleInfo(
                        file = videoFile,
                        title = title,
                        durationMs = 10000L,
                        resolution = "1280x720"
                    )
                )
            }
        }

        sampleList
    }

    private data class PendingBuffer(
        val isVideo: Boolean,
        val data: ByteArray,
        val info: MediaCodec.BufferInfo
    )

    private fun selectColorFormat(encoder: MediaCodec, mimeType: String): Int {
        return try {
            val capabilities = encoder.codecInfo.getCapabilitiesForType(mimeType)
            for (colorFormat in capabilities.colorFormats) {
                if (colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
                    colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) {
                    return colorFormat
                }
            }
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        } catch (e: Exception) {
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        }
    }

    private fun convertBitmapToYUV420SP(
        bitmap: Bitmap,
        width: Int,
        height: Int,
        colorFormat: Int,
        argb: IntArray,
        yuv: ByteArray
    ): ByteArray {
        bitmap.getPixels(argb, 0, width, 0, 0, width, height)

        val yuvSize = width * height * 3 / 2
        var yIndex = 0
        var uvIndex = width * height
        var index = 0

        val isSemiPlanar = (colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)

        for (j in 0 until height) {
            for (i in 0 until width) {
                val pixel = argb[index]
                val r = (pixel and 0x00FF0000) shr 16
                val g = (pixel and 0x0000FF00) shr 8
                val b = (pixel and 0x000000FF)

                var y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                var u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                var v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128

                if (y < 0) y = 0 else if (y > 255) y = 255
                if (u < 0) u = 0 else if (u > 255) u = 255
                if (v < 0) v = 0 else if (v > 255) v = 255

                yuv[yIndex++] = y.toByte()

                if (j % 2 == 0 && i % 2 == 0) {
                    if (isSemiPlanar) {
                        if (uvIndex < yuvSize - 1) {
                            yuv[uvIndex++] = u.toByte()
                            yuv[uvIndex++] = v.toByte()
                        }
                    } else {
                        // Planar YUV420P
                        val uOffset = width * height
                        val vOffset = uOffset + (width * height / 4)
                        val planeIdx = (j / 2) * (width / 2) + (i / 2)
                        if (uOffset + planeIdx < yuvSize) {
                            yuv[uOffset + planeIdx] = u.toByte()
                        }
                        if (vOffset + planeIdx < yuvSize) {
                            yuv[vOffset + planeIdx] = v.toByte()
                        }
                    }
                }
                index++
            }
        }
        return yuv
    }

    fun getAudioDurationSeconds(context: Context, audioUriString: String?): Int {
        if (audioUriString.isNullOrBlank() || audioUriString.startsWith("sample_")) return 15
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(audioUriString)
            if (uri.scheme == "file" || uri.scheme == null) {
                retriever.setDataSource(uri.path ?: audioUriString)
            } else {
                var loaded = false
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        retriever.setDataSource(pfd.fileDescriptor)
                        loaded = true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Retriever openFileDescriptor failed: ${e.message}")
                }
                if (!loaded) {
                    retriever.setDataSource(context, uri)
                }
            }
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val timeMs = durationStr?.toLongOrNull() ?: 15000L
            retriever.release()
            val sec = (timeMs / 1000L).toInt()
            if (sec > 0) sec else 15
        } catch (e: Exception) {
            Log.e(TAG, "Error getting audio duration for $audioUriString", e)
            try { retriever.release() } catch (ex: Exception) {}
            15
        }
    }

    fun renderAudioWithStillImageMp4(
        context: Context,
        outputFile: File,
        title: String,
        audioUriString: String?,
        stillImageUriString: String?,
        theme: String = "LOFI_CHILL",
        durationSeconds: Int = -1,
        settings: com.example.data.db.StreamSettingsEntity? = null
    ) {
        val actualDuration = if (durationSeconds <= 0) {
            getAudioDurationSeconds(context, audioUriString)
        } else {
            durationSeconds
        }

        val accentIndex = when (theme) {
            "CYBERPUNK" -> 1
            "RETRO_RADIO" -> 2
            "SUNSET_LOUNGE" -> 3
            else -> 0
        }
        val bgColor = when (theme) {
            "CYBERPUNK" -> Color.parseColor("#080E1A")
            "RETRO_RADIO" -> Color.parseColor("#1C1008")
            "SUNSET_LOUNGE" -> Color.parseColor("#2A0A18")
            else -> Color.parseColor("#0E061E")
        }

        createMp4Video(
            outputFile = outputFile,
            title = title,
            bgColor = bgColor,
            accentIndex = accentIndex,
            durationSeconds = actualDuration,
            context = context,
            customStillImageUri = stillImageUriString,
            audioUriString = audioUriString,
            settings = settings
        )
    }

    private fun extractPcmFromAudioUri(
        context: Context,
        audioUriString: String,
        targetDurationSeconds: Int
    ): ByteArray? {
        if (audioUriString.startsWith("sample_")) return null
        val extractor = MediaExtractor()
        return try {
            val uri = Uri.parse(audioUriString)
            if (uri.scheme == "file" || uri.scheme == null) {
                extractor.setDataSource(uri.path ?: audioUriString)
            } else {
                var loaded = false
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        extractor.setDataSource(pfd.fileDescriptor)
                        loaded = true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "openFileDescriptor failed for $audioUriString: ${e.message}")
                }
                if (!loaded) {
                    try {
                        val localPath = UriUtils.copyUriToInternalFile(context, uri, "audio_fallback")
                        val localUri = Uri.parse(localPath)
                        if (localUri.scheme == "file" || localUri.scheme == null) {
                            extractor.setDataSource(localUri.path ?: localPath)
                            loaded = true
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Fallback copy failed for $audioUriString", e)
                    }
                }
                if (!loaded) {
                    extractor.setDataSource(context, uri, null)
                }
            }
            var audioTrackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    format = f
                    break
                }
            }
            if (audioTrackIdx < 0 || format == null) {
                extractor.release()
                return null
            }
            extractor.selectTrack(audioTrackIdx)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            val decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            val pcmStream = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var isExtractorEos = false
            var isDecoderEos = false
            val maxBytes = 44100 * 2 * 2 * Math.max(targetDurationSeconds, 600)

            while (!isDecoderEos && pcmStream.size() < maxBytes) {
                if (!isExtractorEos) {
                    val inputIdx = decoder.dequeueInputBuffer(10000)
                    if (inputIdx >= 0) {
                        val inputBuf = decoder.getInputBuffer(inputIdx)
                        if (inputBuf != null) {
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inputIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isExtractorEos = true
                            } else {
                                val pts = extractor.sampleTime
                                decoder.queueInputBuffer(inputIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outputIdx = decoder.dequeueOutputBuffer(bufferInfo, 10000)
                if (outputIdx >= 0) {
                    val outputBuf = decoder.getOutputBuffer(outputIdx)
                    if (outputBuf != null && bufferInfo.size > 0) {
                        val chunk = ByteArray(bufferInfo.size)
                        outputBuf.position(bufferInfo.offset)
                        outputBuf.get(chunk)

                        val channelCount = try {
                            if (decoder.outputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            } else {
                                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        } catch (e: Exception) { 2 }

                        if (channelCount == 1) {
                            // Expand Mono PCM shorts to Stereo short pairs (Left + Right)
                            val shortCount = chunk.size / 2
                            val monoBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val stereoBuf = ByteBuffer.allocate(chunk.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                            while (monoBuf.hasRemaining()) {
                                val s = monoBuf.get()
                                stereoBuf.putShort(s)
                                stereoBuf.putShort(s)
                            }
                            pcmStream.write(stereoBuf.array())
                        } else {
                            pcmStream.write(chunk)
                        }
                    }
                    decoder.releaseOutputBuffer(outputIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isDecoderEos = true
                    }
                }
            }

            try { decoder.stop() } catch (e: Exception) {}
            try { decoder.release() } catch (e: Exception) {}
            try { extractor.release() } catch (e: Exception) {}
            val result = pcmStream.toByteArray()
            if (result.isNotEmpty()) result else null
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting PCM from audio URI: $audioUriString", e)
            try { extractor.release() } catch (ex: Exception) {}
            null
        }
    }

    private fun drawIPhoneGlassBlurOverlayOnCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        title: String,
        settings: com.example.data.db.StreamSettingsEntity?,
        frameIndex: Int,
        paint: Paint
    ) {
        val showOverlay = settings?.showAudioNameOverlay ?: true
        if (!showOverlay || title.isBlank()) return

        val style = settings?.audioNameStyle ?: "GLASS_BLUR"
        val position = settings?.audioNamePosition ?: "BOTTOM_LEFT"
        val scale = settings?.audioNameScale ?: "MEDIUM"
        val prefix = settings?.customAudioName ?: ""
        val showEq = settings?.showEqualizerIcon ?: true

        val displayText = if (prefix.isNotBlank()) "$prefix: $title" else title

        val textSize = when (scale) {
            "SMALL" -> 22f
            "LARGE" -> 34f
            else -> 28f
        }

        val paddingH = when (scale) {
            "SMALL" -> 24f
            "LARGE" -> 40f
            else -> 32f
        }

        val paddingV = when (scale) {
            "SMALL" -> 14f
            "LARGE" -> 22f
            else -> 18f
        }

        val cornerRadius = when (scale) {
            "SMALL" -> 20f
            "LARGE" -> 32f
            else -> 26f
        }

        paint.textSize = textSize
        paint.style = Paint.Style.FILL
        val textWidth = paint.measureText(displayText)
        val eqWidth = if (showEq) 46f else 0f
        val eqSpacing = if (showEq) 14f else 0f

        val pillWidth = textWidth + eqWidth + eqSpacing + (paddingH * 2f)
        val pillHeight = textSize + (paddingV * 2f)

        val posX = when (position) {
            "BOTTOM_CENTER", "TOP_CENTER", "CENTER" -> (width - pillWidth) / 2f
            "BOTTOM_RIGHT", "TOP_RIGHT" -> width - pillWidth - 50f
            else -> 50f
        }

        val posY = when (position) {
            "TOP_LEFT", "TOP_CENTER", "TOP_RIGHT" -> 50f
            "CENTER" -> (height - pillHeight) / 2f
            else -> height - pillHeight - 60f
        }

        val rectF = android.graphics.RectF(posX, posY, posX + pillWidth, posY + pillHeight)

        // Draw Pill Background
        paint.style = Paint.Style.FILL
        when (style) {
            "GLASS_BLUR" -> paint.color = Color.argb(65, 255, 255, 255)
            "NEON_CYBER" -> paint.color = Color.argb(230, 15, 23, 42)
            "SOLID_PILL" -> paint.color = Color.argb(220, 10, 10, 10)
            "MINIMAL_OUTLINE" -> paint.color = Color.argb(20, 0, 0, 0)
            "GRADIENT_LOFI" -> paint.color = Color.argb(190, 88, 28, 135)
            else -> paint.color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, paint)

        // Draw Pill Border
        paint.style = Paint.Style.STROKE
        when (style) {
            "GLASS_BLUR" -> {
                paint.color = Color.argb(140, 255, 255, 255)
                paint.strokeWidth = 3f
            }
            "NEON_CYBER" -> {
                paint.color = Color.parseColor("#53FC18")
                paint.strokeWidth = 4f
            }
            "SOLID_PILL" -> {
                paint.color = Color.argb(60, 255, 255, 255)
                paint.strokeWidth = 2f
            }
            "MINIMAL_OUTLINE" -> {
                paint.color = Color.argb(230, 255, 255, 255)
                paint.strokeWidth = 4f
            }
            "GRADIENT_LOFI" -> {
                paint.color = Color.parseColor("#00E5FF")
                paint.strokeWidth = 3f
            }
            else -> {
                paint.color = Color.argb(140, 255, 255, 255)
                paint.strokeWidth = 3f
            }
        }
        canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, paint)

        // Draw Animated Frequency Equalizer (Hz Bars "up down")
        var startTextX = posX + paddingH
        if (showEq) {
            paint.style = Paint.Style.FILL
            val eqColor = when (style) {
                "NEON_CYBER" -> Color.parseColor("#53FC18") // Kick Green
                "GRADIENT_LOFI" -> Color.parseColor("#FF007F") // Neon Pink
                else -> Color.parseColor("#00E5FF") // Electric Cyan
            }
            paint.color = eqColor
            val barW = 6f
            val barGap = 4f
            val maxBarH = textSize * 0.85f
            val eqBaseY = posY + paddingV + (textSize * 0.95f)
            val barOffsets = doubleArrayOf(0.0, 1.4, 2.8, 0.7, 2.1)
            for (b in 0..4) {
                val factor = 0.25f + (Math.abs(Math.sin((frameIndex * 0.35) + barOffsets[b])).toFloat() * 0.75f)
                val barH = Math.max(6f, maxBarH * factor)
                val bx = posX + paddingH + (b * (barW + barGap))
                canvas.drawRoundRect(bx, eqBaseY - barH, bx + barW, eqBaseY, 3f, 3f, paint)
            }
            val totalEqW = (5 * barW) + (4 * barGap)
            startTextX += totalEqW + eqSpacing
        }

        // Draw Text
        paint.style = Paint.Style.FILL
        paint.textSize = textSize
        paint.textAlign = Paint.Align.LEFT
        paint.color = if (style == "NEON_CYBER") Color.parseColor("#53FC18") else Color.WHITE
        canvas.drawText(displayText, startTextX, posY + paddingV + (textSize * 0.82f), paint)
    }

    private fun createMp4Video(
        outputFile: File,
        title: String,
        bgColor: Int,
        accentIndex: Int,
        durationSeconds: Int = 10,
        context: Context? = null,
        customStillImageUri: String? = null,
        audioUriString: String? = null,
        settings: com.example.data.db.StreamSettingsEntity? = null
    ) {
        val actualDuration = if (durationSeconds <= 0 && context != null) {
            getAudioDurationSeconds(context, audioUriString)
        } else if (durationSeconds <= 0) {
            15
        } else {
            durationSeconds
        }

        val width = 1280
        val height = 720
        val fps = 30
        val bitRate = 2500000

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val colorFormat = selectColorFormat(videoEncoder, MediaFormat.MIMETYPE_VIDEO_AVC)

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        videoEncoder.start()

        // Configure AAC Audio Encoder
        val sampleRate = 44100
        val channelCount = 2
        val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        audioEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        audioEncoder.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var muxerStarted = false
        var videoWrittenCount = 0
        var audioWrittenCount = 0

        val pendingBuffers = mutableListOf<PendingBuffer>()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val argbBuffer = IntArray(width * height)
        val yuvBuffer = ByteArray(width * height * 3 / 2)

        var customBitmap: Bitmap? = null
        if (!customStillImageUri.isNullOrBlank() && context != null) {
            try {
                val inputStream = UriUtils.getInputStream(context, customStillImageUri)
                if (inputStream != null) {
                    val loaded = BitmapFactory.decodeStream(inputStream)
                    inputStream.close()
                    if (loaded != null) {
                        customBitmap = Bitmap.createScaledBitmap(loaded, width, height, true)
                        if (customBitmap != loaded && !loaded.isRecycled) {
                            loaded.recycle()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading custom still image: $customStillImageUri", e)
            }
        }

        val extractedPcmBytes: ByteArray? = if (!audioUriString.isNullOrBlank() && context != null) {
            extractPcmFromAudioUri(context, audioUriString, actualDuration)
        } else null

        val pcmSec = if (extractedPcmBytes != null && extractedPcmBytes.isNotEmpty()) {
            (extractedPcmBytes.size.toDouble() / (sampleRate * channelCount * 2)).toInt()
        } else 0
        val finalDurationSec = if (pcmSec > 0) pcmSec else actualDuration

        val totalVideoFrames = (fps * finalDurationSec).toLong()
        val pcmChunkSize = 1024 * channelCount * 2
        val totalAudioChunks = if (extractedPcmBytes != null && extractedPcmBytes.isNotEmpty()) {
            (extractedPcmBytes.size + pcmChunkSize - 1) / pcmChunkSize
        } else {
            ((finalDurationSec * sampleRate.toDouble()) / 1024.0).toInt()
        }

        val accentColors = listOf("#53FC18", "#00E5FF", "#FF007A")
        val accentColor = Color.parseColor(accentColors[accentIndex % accentColors.size])

        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps
        val audioChunkDurationUs = 1024 * 1_000_000L / sampleRate

        val baseFreq = when (accentIndex % 3) {
            0 -> 440.0
            1 -> 523.25
            else -> 659.25
        }

        fun flushPendingBuffersIfReady() {
            if (videoTrackIndex >= 0 && audioTrackIndex >= 0 && !muxerStarted) {
                try {
                    muxer.start()
                    muxerStarted = true
                    for (item in pendingBuffers) {
                        val trackIdx = if (item.isVideo) videoTrackIndex else audioTrackIndex
                        if (trackIdx >= 0) {
                            val bb = ByteBuffer.wrap(item.data)
                            muxer.writeSampleData(trackIdx, bb, item.info)
                            if (item.isVideo) videoWrittenCount++ else audioWrittenCount++
                        }
                    }
                    pendingBuffers.clear()
                } catch (e: Exception) {
                    Log.e(TAG, "Error starting muxer in flushPendingBuffersIfReady", e)
                }
            }
        }

        fun drainVideoEncoder(timeoutUs: Long = 0L): Boolean {
            var reachedEos = false
            while (true) {
                val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (videoTrackIndex < 0) {
                        videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                        flushPendingBuffersIfReady()
                    }
                } else if (outIdx >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        reachedEos = true
                    }
                    val encodedData = videoEncoder.getOutputBuffer(outIdx)
                    if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val dataCopy = ByteArray(bufferInfo.size)
                        encodedData.position(bufferInfo.offset)
                        encodedData.get(dataCopy, 0, bufferInfo.size)

                        val infoCopy = MediaCodec.BufferInfo().apply {
                            set(0, bufferInfo.size, bufferInfo.presentationTimeUs, bufferInfo.flags)
                        }

                        if (muxerStarted) {
                            val bb = ByteBuffer.wrap(dataCopy)
                            muxer.writeSampleData(videoTrackIndex, bb, infoCopy)
                            videoWrittenCount++
                        } else {
                            pendingBuffers.add(PendingBuffer(isVideo = true, data = dataCopy, info = infoCopy))
                        }
                    }
                    videoEncoder.releaseOutputBuffer(outIdx, false)
                } else break
            }
            return reachedEos
        }

        fun drainAudioEncoder(timeoutUs: Long = 0L): Boolean {
            var reachedEos = false
            while (true) {
                val outIdx = audioEncoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (audioTrackIndex < 0) {
                        audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                        flushPendingBuffersIfReady()
                    }
                } else if (outIdx >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        reachedEos = true
                    }
                    val encodedData = audioEncoder.getOutputBuffer(outIdx)
                    if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val dataCopy = ByteArray(bufferInfo.size)
                        encodedData.position(bufferInfo.offset)
                        encodedData.get(dataCopy, 0, bufferInfo.size)

                        val infoCopy = MediaCodec.BufferInfo().apply {
                            set(0, bufferInfo.size, bufferInfo.presentationTimeUs, bufferInfo.flags)
                        }

                        if (muxerStarted) {
                            val bb = ByteBuffer.wrap(dataCopy)
                            muxer.writeSampleData(audioTrackIndex, bb, infoCopy)
                            audioWrittenCount++
                        } else {
                            pendingBuffers.add(PendingBuffer(isVideo = false, data = dataCopy, info = infoCopy))
                        }
                    }
                    audioEncoder.releaseOutputBuffer(outIdx, false)
                } else break
            }
            return reachedEos
        }

        var videoFrameIndex = 0L
        var audioChunkIndex = 0L
        var extractedPcmReadOffset = 0

        while (videoFrameIndex < totalVideoFrames || audioChunkIndex < totalAudioChunks) {
            val nextVideoPtsUs = videoFrameIndex * frameDurationUs
            val nextAudioPtsUs = audioChunkIndex * audioChunkDurationUs

            if (videoFrameIndex < totalVideoFrames && (audioChunkIndex >= totalAudioChunks || nextVideoPtsUs <= nextAudioPtsUs)) {
                val presentationTimeUs = videoFrameIndex * frameDurationUs

                // Render visual canvas
                if (customBitmap != null) {
                    canvas.drawBitmap(customBitmap, 0f, 0f, paint)
                } else {
                    canvas.drawColor(bgColor)

                    // Grid
                    paint.color = Color.argb(30, 255, 255, 255)
                    paint.strokeWidth = 2f
                    paint.style = Paint.Style.STROKE
                    for (gx in 0..width step 80) {
                        canvas.drawLine(gx.toFloat(), 0f, gx.toFloat(), height.toFloat(), paint)
                    }
                    for (gy in 0..height step 80) {
                        canvas.drawLine(0f, gy.toFloat(), width.toFloat(), gy.toFloat(), paint)
                    }

                    // Pulsing circle
                    val pulseRadius = 140f + (Math.sin(videoFrameIndex * 0.15).toFloat() * 30f)
                    paint.style = Paint.Style.FILL
                    paint.color = accentColor
                    paint.alpha = 180
                    canvas.drawCircle(width / 2f, height / 2f - 60f, pulseRadius, paint)

                    // Equalizer bars
                    paint.style = Paint.Style.FILL
                    paint.color = accentColor
                    val barCount = 24
                    val barWidth = 14f
                    val startX = width / 2f - (barCount * (barWidth + 8f)) / 2f
                    for (b in 0 until barCount) {
                        val h = 20f + Math.abs(Math.sin((videoFrameIndex + b * 3) * 0.2)).toFloat() * 100f
                        val x = startX + b * (barWidth + 8f)
                        val y = height / 2f + 90f
                        canvas.drawRect(x, y - h, x + barWidth, y, paint)
                    }
                }

                // Draw iPhone Glass Blur Badge Overlay directly onto video frame
                drawIPhoneGlassBlurOverlayOnCanvas(canvas, width, height, title, settings, videoFrameIndex.toInt(), paint)

                // Convert canvas bitmap to YUV byte array using reusable buffers
                val yuvBytes = convertBitmapToYUV420SP(bitmap, width, height, colorFormat, argbBuffer, yuvBuffer)

                // Feed video input buffer
                val inputIdx = videoEncoder.dequeueInputBuffer(10000)
                if (inputIdx >= 0) {
                    val inputBuf = videoEncoder.getInputBuffer(inputIdx)
                    if (inputBuf != null) {
                        inputBuf.clear()
                        val bytesToPut = Math.min(yuvBytes.size, inputBuf.capacity())
                        inputBuf.put(yuvBytes, 0, bytesToPut)
                        try {
                            videoEncoder.queueInputBuffer(inputIdx, 0, bytesToPut, presentationTimeUs, 0)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Log.e(TAG, "Error queuing video input buffer at frame $videoFrameIndex", e)
                        }
                        videoFrameIndex++
                    }
                }
            }

            if (audioChunkIndex < totalAudioChunks && (videoFrameIndex >= totalVideoFrames || nextAudioPtsUs <= nextVideoPtsUs)) {
                val audioPtsUs = audioChunkIndex * audioChunkDurationUs
                val pcmSamples = 1024
                val pcmBytes = ByteArray(pcmSamples * channelCount * 2)
                val pcmBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

                var bytesCopied = 0
                if (extractedPcmBytes != null && extractedPcmBytes.isNotEmpty()) {
                    bytesCopied = Math.min(pcmBytes.size, extractedPcmBytes.size - extractedPcmReadOffset)
                    if (bytesCopied > 0) {
                        System.arraycopy(extractedPcmBytes, extractedPcmReadOffset, pcmBytes, 0, bytesCopied)
                    }
                } else {
                    for (s in 0 until pcmSamples) {
                        val timeSec = (audioPtsUs + s * 1_000_000L / sampleRate) / 1_000_000.0
                        val freq = baseFreq + Math.sin(timeSec * 2.0) * 50.0
                        val sampleVal = (Math.sin(2.0 * Math.PI * freq * timeSec) * 12000.0).toInt().toShort()
                        pcmBuf.putShort(sampleVal) // Left
                        pcmBuf.putShort(sampleVal) // Right
                    }
                }

                val inputAudioIndex = audioEncoder.dequeueInputBuffer(10000)
                if (inputAudioIndex >= 0) {
                    val inputBuf = audioEncoder.getInputBuffer(inputAudioIndex)
                    if (inputBuf != null) {
                        inputBuf.clear()
                        val bytesToPut = Math.min(pcmBytes.size, inputBuf.capacity())
                        inputBuf.put(pcmBytes, 0, bytesToPut)
                        val actualAdvanced = if (extractedPcmBytes != null && extractedPcmBytes.isNotEmpty()) Math.max(1, bytesCopied) else pcmBytes.size
                        try {
                            audioEncoder.queueInputBuffer(inputAudioIndex, 0, bytesToPut, audioPtsUs, 0)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            Log.e(TAG, "Error queuing audio input buffer at chunk $audioChunkIndex", e)
                        }
                        extractedPcmReadOffset += actualAdvanced
                        audioChunkIndex++
                    }
                }
            }

            drainVideoEncoder(1000L)
            drainAudioEncoder(1000L)
        }

        // End of stream
        var eosQueuedVideo = false
        val videoEosStart = System.currentTimeMillis()
        while (!eosQueuedVideo && System.currentTimeMillis() - videoEosStart < 2000) {
            val lastInputVideoIdx = videoEncoder.dequeueInputBuffer(10000)
            if (lastInputVideoIdx >= 0) {
                try {
                    videoEncoder.queueInputBuffer(lastInputVideoIdx, 0, 0, totalVideoFrames * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.e(TAG, "Error queuing video EOS", e)
                }
                eosQueuedVideo = true
            }
        }

        var eosQueuedAudio = false
        val audioEosStart = System.currentTimeMillis()
        while (!eosQueuedAudio && System.currentTimeMillis() - audioEosStart < 2000) {
            val lastInputAudioIdx = audioEncoder.dequeueInputBuffer(10000)
            if (lastInputAudioIdx >= 0) {
                try {
                    audioEncoder.queueInputBuffer(lastInputAudioIdx, 0, 0, audioChunkIndex * audioChunkDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.e(TAG, "Error queuing audio EOS", e)
                }
                eosQueuedAudio = true
            }
        }

        var videoEos = false
        var audioEos = false
        val drainStart = System.currentTimeMillis()
        while ((!videoEos || !audioEos) && (System.currentTimeMillis() - drainStart < 5000)) {
            if (!videoEos) videoEos = drainVideoEncoder(10000L)
            if (!audioEos) audioEos = drainAudioEncoder(10000L)
        }

        if (!muxerStarted) {
            if (videoTrackIndex < 0) {
                try { videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat) } catch (e: Exception) {}
            }
            if (audioTrackIndex < 0) {
                try { audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat) } catch (e: Exception) {}
            }
            if (videoTrackIndex >= 0 && audioTrackIndex >= 0) {
                try {
                    muxer.start()
                    muxerStarted = true
                    for (item in pendingBuffers) {
                        val trackIdx = if (item.isVideo) videoTrackIndex else audioTrackIndex
                        if (trackIdx >= 0) {
                            val bb = ByteBuffer.wrap(item.data)
                            muxer.writeSampleData(trackIdx, bb, item.info)
                            if (item.isVideo) videoWrittenCount++ else audioWrittenCount++
                        }
                    }
                    pendingBuffers.clear()
                } catch (e: Exception) {
                    Log.e(TAG, "Error starting muxer in finish block", e)
                }
            }
        }

        try {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
            customBitmap?.let { if (!it.isRecycled) it.recycle() }
            try { videoEncoder.stop() } catch (e: Exception) {}
            try { videoEncoder.release() } catch (e: Exception) {}
            try { audioEncoder.stop() } catch (e: Exception) {}
            try { audioEncoder.release() } catch (e: Exception) {}

            if (muxerStarted) {
                try {
                    if (videoWrittenCount > 0 && audioWrittenCount > 0) {
                        muxer.stop()
                    } else {
                        Log.w(TAG, "Muxer stop skipped because sample counts (video=$videoWrittenCount, audio=$audioWrittenCount) incomplete")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Muxer stop handled exception: ${e.message}")
                }
                muxerStarted = false
            }
            try {
                muxer.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing muxer", e)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e(TAG, "Error cleaning up encoder/muxer", e)
        }
    }
}
