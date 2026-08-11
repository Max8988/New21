package com.example.rtmp

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import javax.net.ssl.SSLSocketFactory

class RtmpClient {
    private var socket: Socket? = null
    private var outputStream: DataOutputStream? = null
    private var inputStream: DataInputStream? = null
    private var isConnected = false
    private var isPublishing = false

    private var targetHost: String = ""
    private var targetPort: Int = 1935
    private var appName: String = "app"
    private var streamName: String = ""
    private var isSsl: Boolean = false

    private var chunkSizeBytes = 128
    private var activeStreamId = 1

    companion object {
        private const val TAG = "RtmpClient"
        private const val RTMP_TYPE_CHUNK_SIZE = 1
        private const val RTMP_TYPE_AUDIO = 8
        private const val RTMP_TYPE_VIDEO = 9
        private const val RTMP_TYPE_AMF0_META = 18
        private const val RTMP_TYPE_INVOCATION = 20
    }

    suspend fun connectAndPublish(rtmpUrl: String, streamKey: String): Boolean = withContext(Dispatchers.IO) {
        try {
            var cleanUrl = rtmpUrl.trim()
            var cleanKey = streamKey.trim()

            // Handle case where user pasted stream key into RTMP URL field (e.g. .../app/sk_...)
            if (cleanUrl.contains("/sk_")) {
                val lastSlashIdx = cleanUrl.lastIndexOf('/')
                if (lastSlashIdx > 0) {
                    if (cleanKey.isEmpty()) {
                        cleanKey = cleanUrl.substring(lastSlashIdx + 1)
                    }
                    cleanUrl = cleanUrl.substring(0, lastSlashIdx)
                }
            }

            val formattedUrl = if (cleanUrl.startsWith("rtmp://", ignoreCase = true) || cleanUrl.startsWith("rtmps://", ignoreCase = true)) {
                cleanUrl
            } else {
                "rtmps://$cleanUrl"
            }

            val uri = URI(formattedUrl)
            isSsl = uri.scheme.equals("rtmps", ignoreCase = true)
            targetHost = uri.host ?: ""
            if (targetHost.isEmpty() && formattedUrl.isNotEmpty()) {
                val noScheme = formattedUrl.replace("rtmps://", "", ignoreCase = true).replace("rtmp://", "", ignoreCase = true)
                targetHost = noScheme.split("/")[0].split(":")[0]
            }

            targetPort = if (uri.port > 0) uri.port else if (isSsl) 443 else 1935
            
            var path = uri.path ?: "/app"
            if (path.startsWith("/")) path = path.substring(1)
            if (path.endsWith("/")) path = path.substring(0, path.length - 1)
            
            // If path contains multiple parts like app/key
            if (path.contains("/")) {
                val parts = path.split("/")
                appName = parts[0]
                if (cleanKey.isEmpty() && parts.size > 1) {
                    cleanKey = parts[1]
                }
            } else {
                appName = if (path.isNotEmpty()) path else "app"
            }
            streamName = cleanKey

            Log.i(TAG, "Connecting to RTMP Server host=$targetHost, port=$targetPort, app=$appName, ssl=$isSsl")

            val rawSocket = Socket()
            rawSocket.connect(InetSocketAddress(targetHost, targetPort), 10000)

            socket = if (isSsl) {
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val sslSocket = sslFactory.createSocket(rawSocket, targetHost, targetPort, true) as javax.net.ssl.SSLSocket
                try {
                    val sslParams = sslSocket.sslParameters
                    sslParams.serverNames = listOf(javax.net.ssl.SNIHostName(targetHost))
                    sslSocket.sslParameters = sslParams
                } catch (e: Exception) {
                    Log.w(TAG, "SNI hostname parameter not available: ${e.message}")
                }
                sslSocket.startHandshake()
                sslSocket
            } else {
                rawSocket
            }

            outputStream = DataOutputStream(BufferedOutputStream(socket!!.getOutputStream(), 65536))
            inputStream = DataInputStream(BufferedInputStream(socket!!.getInputStream(), 65536))

            // Perform C0/C1 handshake
            if (!performHandshake()) {
                Log.e(TAG, "RTMP Handshake failed")
                close()
                return@withContext false
            }

            // Send RTMP Connect AMF command
            sendRtmpConnectCommand()
            
            // Set chunk size
            chunkSizeBytes = 4096
            sendSetChunkSize(chunkSizeBytes)

            // ReleaseStream and FCPublish (Required by Kick / FMLE ingest servers)
            sendReleaseStreamCommand(streamName)
            sendFcPublishCommand(streamName)

            // Create Stream Command
            sendCreateStreamCommand()

            // Publish Command
            sendPublishCommand(streamName)

            isConnected = true
            isPublishing = true

            // Start draining incoming control responses asynchronously
            startIncomingDataDrainer()

            Log.i(TAG, "RTMP Stream publish successfully established to Kick!")
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect and publish RTMP stream", e)
            close()
            return@withContext false
        }
    }

    private fun performHandshake(): Boolean {
        val out = outputStream ?: return false
        val inp = inputStream ?: return false

        // C0 + C1
        val c0c1 = ByteArray(1 + 1536)
        c0c1[0] = 0x03 // RTMP version 3
        val timeMs = System.currentTimeMillis() / 1000
        c0c1[1] = ((timeMs shr 24) and 0xFF).toByte()
        c0c1[2] = ((timeMs shr 16) and 0xFF).toByte()
        c0c1[3] = ((timeMs shr 8) and 0xFF).toByte()
        c0c1[4] = (timeMs and 0xFF).toByte()

        out.write(c0c1)
        out.flush()

        // Read S0 + S1
        val s0s1 = ByteArray(1 + 1536)
        inp.readFully(s0s1)
        if (s0s1[0] != 0x03.toByte()) {
            Log.w(TAG, "Handshake version mismatch: ${s0s1[0]}")
        }

        // Send C2 (copy of S1)
        val c2 = ByteArray(1536)
        System.arraycopy(s0s1, 1, c2, 0, 1536)
        out.write(c2)
        out.flush()

        // Read S2
        val s2 = ByteArray(1536)
        inp.readFully(s2)

        return true
    }

    private fun sendSetChunkSize(newSize: Int) {
        val payload = ByteArray(4)
        payload[0] = ((newSize shr 24) and 0xFF).toByte()
        payload[1] = ((newSize shr 16) and 0xFF).toByte()
        payload[2] = ((newSize shr 8) and 0xFF).toByte()
        payload[3] = (newSize and 0xFF).toByte()

        writeRtmpPacket(
            csid = 2,
            typeId = RTMP_TYPE_CHUNK_SIZE,
            streamId = 0,
            timestampMs = 0,
            payload = payload
        )
    }

    private fun sendRtmpConnectCommand() {
        val bos = java.io.ByteArrayOutputStream()
        writeAmfString(bos, "connect")
        writeAmfNumber(bos, 1.0) // Transaction ID
        
        // Command Object
        bos.write(0x03) // AMF Object
        writeAmfPropertyString(bos, "app", appName)
        writeAmfPropertyString(bos, "flashVer", "FMLE/3.0 (compatible; FMSc/1.0)")
        val scheme = if (isSsl) "rtmps" else "rtmp"
        val tcUrl = "$scheme://$targetHost/$appName"
        writeAmfPropertyString(bos, "tcUrl", tcUrl)
        writeAmfPropertyString(bos, "type", "nonprivate")
        bos.write(0x00)
        bos.write(0x00)
        bos.write(0x09) // Object End

        writeRtmpPacket(
            csid = 3,
            typeId = RTMP_TYPE_INVOCATION,
            streamId = 0,
            timestampMs = 0,
            payload = bos.toByteArray()
        )
    }

    private fun sendReleaseStreamCommand(streamKey: String) {
        val bos = java.io.ByteArrayOutputStream()
        writeAmfString(bos, "releaseStream")
        writeAmfNumber(bos, 2.0)
        bos.write(0x05) // AMF Null
        writeAmfString(bos, streamKey)

        writeRtmpPacket(
            csid = 3,
            typeId = RTMP_TYPE_INVOCATION,
            streamId = 0,
            timestampMs = 0,
            payload = bos.toByteArray()
        )
    }

    private fun sendFcPublishCommand(streamKey: String) {
        val bos = java.io.ByteArrayOutputStream()
        writeAmfString(bos, "FCPublish")
        writeAmfNumber(bos, 3.0)
        bos.write(0x05) // AMF Null
        writeAmfString(bos, streamKey)

        writeRtmpPacket(
            csid = 3,
            typeId = RTMP_TYPE_INVOCATION,
            streamId = 0,
            timestampMs = 0,
            payload = bos.toByteArray()
        )
    }

    private fun sendCreateStreamCommand() {
        val bos = java.io.ByteArrayOutputStream()
        writeAmfString(bos, "createStream")
        writeAmfNumber(bos, 4.0)
        bos.write(0x05) // AMF Null

        writeRtmpPacket(
            csid = 3,
            typeId = RTMP_TYPE_INVOCATION,
            streamId = 0,
            timestampMs = 0,
            payload = bos.toByteArray()
        )
    }

    private fun sendPublishCommand(streamKey: String) {
        val bos = java.io.ByteArrayOutputStream()
        writeAmfString(bos, "publish")
        writeAmfNumber(bos, 5.0)
        bos.write(0x05) // AMF Null
        writeAmfString(bos, streamKey)
        writeAmfString(bos, "live")

        writeRtmpPacket(
            csid = 8,
            typeId = RTMP_TYPE_INVOCATION,
            streamId = activeStreamId,
            timestampMs = 0,
            payload = bos.toByteArray()
        )
    }

    private fun startIncomingDataDrainer() {
        Thread {
            try {
                val inp = inputStream ?: return@Thread
                val buffer = ByteArray(8192)
                while (isConnected && socket?.isClosed == false) {
                    val read = inp.read(buffer)
                    if (read < 0) break
                }
            } catch (e: Exception) {
                // Connection closed or finished
            }
        }.apply {
            isDaemon = true
            name = "RtmpDrainThread"
            start()
        }
    }

    suspend fun sendMetaData(
        width: Int,
        height: Int,
        fps: Int,
        videoBitrateKbps: Int,
        audioSampleRate: Int = 44100
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isPublishing) return@withContext false
        try {
            val bos = java.io.ByteArrayOutputStream()
            writeAmfString(bos, "@setDataFrame")
            writeAmfString(bos, "onMetaData")

            bos.write(0x08) // ECMA Array
            val arraySize = 11
            bos.write((arraySize shr 24) and 0xFF)
            bos.write((arraySize shr 16) and 0xFF)
            bos.write((arraySize shr 8) and 0xFF)
            bos.write(arraySize and 0xFF)

            writeAmfPropertyNumber(bos, "duration", 0.0)
            writeAmfPropertyNumber(bos, "width", width.toDouble())
            writeAmfPropertyNumber(bos, "height", height.toDouble())
            writeAmfPropertyNumber(bos, "videodatarate", videoBitrateKbps.toDouble())
            writeAmfPropertyNumber(bos, "framerate", fps.toDouble())
            writeAmfPropertyNumber(bos, "videocodecid", 7.0) // AVC / H.264
            writeAmfPropertyNumber(bos, "audiodatarate", 128.0)
            writeAmfPropertyNumber(bos, "audiosamplerate", audioSampleRate.toDouble())
            writeAmfPropertyNumber(bos, "audiosamplesize", 16.0)
            writeAmfPropertyNumber(bos, "audiocodecid", 10.0) // AAC
            writeAmfStringProperty(bos, "encoder", "Kick 24/7 Streamer v2.0")

            bos.write(0x00)
            bos.write(0x00)
            bos.write(0x09) // Object End Marker

            writeRtmpPacket(
                csid = 4,
                typeId = RTMP_TYPE_AMF0_META,
                streamId = activeStreamId,
                timestampMs = 0,
                payload = bos.toByteArray()
            )
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Error sending metadata", e)
            return@withContext false
        }
    }

    private fun writeAmfStringProperty(out: java.io.OutputStream, key: String, value: String) {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        out.write((keyBytes.size shr 8) and 0xFF)
        out.write(keyBytes.size and 0xFF)
        out.write(keyBytes)
        out.write(0x02) // AMF String
        val valBytes = value.toByteArray(Charsets.UTF_8)
        out.write((valBytes.size shr 8) and 0xFF)
        out.write(valBytes.size and 0xFF)
        out.write(valBytes)
    }

    suspend fun sendVideoData(data: ByteArray, timestampMs: Long, isKeyFrame: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!isPublishing) return@withContext false
        try {
            writeRtmpPacket(
                csid = 6,
                typeId = RTMP_TYPE_VIDEO,
                streamId = activeStreamId,
                timestampMs = timestampMs,
                payload = data
            )
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Error sending video frame", e)
            return@withContext false
        }
    }

    suspend fun sendAudioData(data: ByteArray, timestampMs: Long): Boolean = withContext(Dispatchers.IO) {
        if (!isPublishing) return@withContext false
        try {
            writeRtmpPacket(
                csid = 7,
                typeId = RTMP_TYPE_AUDIO,
                streamId = activeStreamId,
                timestampMs = timestampMs,
                payload = data
            )
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Error sending audio frame", e)
            return@withContext false
        }
    }

    @Synchronized
    private fun writeRtmpPacket(
        csid: Int,
        typeId: Int,
        streamId: Int,
        timestampMs: Long,
        payload: ByteArray
    ) {
        val out = outputStream ?: return
        val length = payload.size

        // RTMP Header (Format 0 - Full 11-byte header)
        val header = ByteArray(12)
        val fmt = 0
        header[0] = ((fmt shl 6) or csid).toByte()

        val ts = if (timestampMs >= 0xFFFFFF) 0xFFFFFFL else timestampMs
        header[1] = ((ts shr 16) and 0xFF).toByte()
        header[2] = ((ts shr 8) and 0xFF).toByte()
        header[3] = (ts and 0xFF).toByte()

        header[4] = ((length shr 16) and 0xFF).toByte()
        header[5] = ((length shr 8) and 0xFF).toByte()
        header[6] = (length and 0xFF).toByte()

        header[7] = typeId.toByte()

        // Stream ID (Little endian 4 bytes)
        header[8] = (streamId and 0xFF).toByte()
        header[9] = ((streamId shr 8) and 0xFF).toByte()
        header[10] = ((streamId shr 16) and 0xFF).toByte()
        header[11] = ((streamId shr 24) and 0xFF).toByte()

        out.write(header)

        // Extended Timestamp if ts >= 0xFFFFFF
        if (timestampMs >= 0xFFFFFF) {
            val extTs = ByteArray(4)
            extTs[0] = ((timestampMs shr 24) and 0xFF).toByte()
            extTs[1] = ((timestampMs shr 16) and 0xFF).toByte()
            extTs[2] = ((timestampMs shr 8) and 0xFF).toByte()
            extTs[3] = (timestampMs and 0xFF).toByte()
            out.write(extTs)
        }

        // Chunk payload writing
        var offset = 0
        val chunkSize = chunkSizeBytes

        while (offset < length) {
            val bytesToWrite = Math.min(chunkSize, length - offset)
            out.write(payload, offset, bytesToWrite)
            offset += bytesToWrite

            if (offset < length) {
                // Continuation Chunk Header (Format 3)
                val chunkHeader = (3 shl 6) or csid
                out.write(chunkHeader)
                if (timestampMs >= 0xFFFFFF) {
                    val extTs = ByteArray(4)
                    extTs[0] = ((timestampMs shr 24) and 0xFF).toByte()
                    extTs[1] = ((timestampMs shr 16) and 0xFF).toByte()
                    extTs[2] = ((timestampMs shr 8) and 0xFF).toByte()
                    extTs[3] = (timestampMs and 0xFF).toByte()
                    out.write(extTs)
                }
            }
        }

        out.flush()
    }

    private fun writeAmfString(out: java.io.OutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        out.write(0x02) // String marker
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun writeAmfNumber(out: java.io.OutputStream, value: Double) {
        out.write(0x00) // Number marker
        val bits = java.lang.Double.doubleToLongBits(value)
        out.write(((bits shr 56) and 0xFF).toInt())
        out.write(((bits shr 48) and 0xFF).toInt())
        out.write(((bits shr 40) and 0xFF).toInt())
        out.write(((bits shr 32) and 0xFF).toInt())
        out.write(((bits shr 24) and 0xFF).toInt())
        out.write(((bits shr 16) and 0xFF).toInt())
        out.write(((bits shr 8) and 0xFF).toInt())
        out.write((bits and 0xFF).toInt())
    }

    private fun writeAmfPropertyString(out: java.io.OutputStream, key: String, value: String) {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        out.write((keyBytes.size shr 8) and 0xFF)
        out.write(keyBytes.size and 0xFF)
        out.write(keyBytes)

        val valBytes = value.toByteArray(Charsets.UTF_8)
        out.write(0x02)
        out.write((valBytes.size shr 8) and 0xFF)
        out.write(valBytes.size and 0xFF)
        out.write(valBytes)
    }

    private fun writeAmfPropertyNumber(out: java.io.OutputStream, key: String, value: Double) {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        out.write((keyBytes.size shr 8) and 0xFF)
        out.write(keyBytes.size and 0xFF)
        out.write(keyBytes)

        writeAmfNumber(out, value)
    }

    fun close() {
        isConnected = false
        isPublishing = false
        val out = outputStream
        val inStream = inputStream
        val sock = socket
        outputStream = null
        inputStream = null
        socket = null

        CoroutineScope(Dispatchers.IO).launch {
            try {
                out?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing output stream: ${e.message}")
            }
            try {
                inStream?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing input stream: ${e.message}")
            }
            try {
                sock?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing socket: ${e.message}")
            }
        }
    }

    fun isAlive(): Boolean = isConnected && socket?.isConnected == true && socket?.isClosed == false
}
