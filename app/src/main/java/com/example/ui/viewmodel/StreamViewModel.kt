package com.example.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.db.StreamLogEntity
import com.example.data.db.StreamSettingsEntity
import com.example.data.db.VideoEntity
import com.example.data.repository.StreamRepository
import com.example.rtmp.StreamStats
import com.example.service.StreamForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.example.util.UriUtils
import kotlinx.coroutines.Dispatchers

class StreamViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "StreamViewModel"
    }

    private val repository: StreamRepository
    val videos: StateFlow<List<VideoEntity>>
    val settings: StateFlow<StreamSettingsEntity?>
    val logs: StateFlow<List<StreamLogEntity>>

    private val _liveStats = MutableStateFlow(StreamStats())
    val liveStats: StateFlow<StreamStats> = _liveStats.asStateFlow()

    private var boundService: StreamForegroundService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StreamForegroundService.StreamBinder
            boundService = binder.getService()
            isBound = true
            Log.i(TAG, "Connected to StreamForegroundService")

            viewModelScope.launch {
                boundService?.statsFlow?.collectLatest { stats ->
                    _liveStats.value = stats
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
            isBound = false
        }
    }

    init {
        val db = AppDatabase.getInstance(application)
        repository = StreamRepository(application, db)

        videos = repository.allVideos.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        settings = repository.streamSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = StreamSettingsEntity()
        )

        logs = repository.recentLogs.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Initialize default settings and sample videos if database is clean
        viewModelScope.launch {
            repository.initializeDefaultsIfEmpty()
        }

        // Bind to service if running
        bindService()
    }

    fun bindService() {
        val intent = Intent(getApplication(), StreamForegroundService::class.java)
        try {
            getApplication<Application>().bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            Log.e(TAG, "Error binding to service", e)
        }
    }

    fun startStream() {
        val context = getApplication<Application>()
        val intent = Intent(context, StreamForegroundService::class.java).apply {
            action = StreamForegroundService.ACTION_START_STREAM
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        bindService()
    }

    fun stopStream() {
        val context = getApplication<Application>()
        val intent = Intent(context, StreamForegroundService::class.java).apply {
            action = StreamForegroundService.ACTION_STOP_STREAM
        }
        context.startService(intent)
    }

    fun skipVideo() {
        val context = getApplication<Application>()
        val intent = Intent(context, StreamForegroundService::class.java).apply {
            action = StreamForegroundService.ACTION_SKIP_VIDEO
        }
        context.startService(intent)
    }

    fun jumpToTrackIndex(index: Int) {
        val context = getApplication<Application>()
        val intent = Intent(context, StreamForegroundService::class.java).apply {
            action = StreamForegroundService.ACTION_JUMP_TRACK
            putExtra(StreamForegroundService.EXTRA_TRACK_INDEX, index)
        }
        context.startService(intent)
    }

    fun addVideoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            var fileName = "Video_${System.currentTimeMillis()}"

            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        fileName = cursor.getString(nameIndex)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving URI file name", e)
            }

            val persistentUriString = UriUtils.copyUriToInternalFile(context, uri, "video")

            repository.addVideo(
                title = fileName,
                uriString = persistentUriString,
                durationMs = 30000L,
                resolution = "1080p"
            )
        }
    }

    fun addAudioFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            var fileName = "AudioTrack_${System.currentTimeMillis()}"

            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        fileName = cursor.getString(nameIndex)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving URI file name", e)
            }

            val persistentUriString = UriUtils.copyUriToInternalFile(context, uri, "audio")

            repository.addAudio(
                title = fileName,
                uriString = persistentUriString,
                durationMs = 180000L
            )
        }
    }

    fun addStarterSampleLoops() {
        viewModelScope.launch {
            repository.addDemoSampleVideos()
        }
    }

    fun toggleVideoEnabled(video: VideoEntity) {
        viewModelScope.launch {
            repository.toggleVideoEnabled(video)
        }
    }

    fun deleteVideo(videoId: Long) {
        viewModelScope.launch {
            repository.deleteVideo(videoId)
        }
    }

    fun moveVideoUp(video: VideoEntity) {
        viewModelScope.launch {
            val currentList = videos.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == video.id }
            if (index > 0) {
                val item = currentList.removeAt(index)
                currentList.add(index - 1, item)
                repository.reorderVideos(currentList)
            }
        }
    }

    fun moveVideoDown(video: VideoEntity) {
        viewModelScope.launch {
            val currentList = videos.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == video.id }
            if (index != -1 && index < currentList.size - 1) {
                val item = currentList.removeAt(index)
                currentList.add(index + 1, item)
                repository.reorderVideos(currentList)
            }
        }
    }

    fun saveSettings(settingsEntity: StreamSettingsEntity) {
        viewModelScope.launch {
            repository.saveSettings(settingsEntity)
        }
    }

    fun setAppThemeMode(mode: String) {
        viewModelScope.launch {
            val current = settings.value ?: StreamSettingsEntity()
            val updated = current.copy(appThemeMode = mode)
            repository.saveSettings(updated)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            try {
                getApplication<Application>().unbindService(serviceConnection)
            } catch (e: Exception) {
                Log.e(TAG, "Error unbinding service", e)
            }
        }
    }
}
