package com.example.util

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AudioPlaybackState(
    val activeRecordingId: String? = null,
    val isPreparing: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val errorMessage: String? = null
)

class AudioPlayerManager(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlayPause(recordingId: String, url: String) {
        val current = _state.value
        if (current.activeRecordingId == recordingId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                progressJob?.cancel()
                _state.value = current.copy(isPlaying = false)
            } else {
                mediaPlayer?.start()
                _state.value = current.copy(isPlaying = true, errorMessage = null)
                startProgressUpdates()
            }
            return
        }

        stopAndRelease()
        _state.value = AudioPlaybackState(
            activeRecordingId = recordingId,
            isPreparing = true
        )

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    mp.start()
                    _state.value = AudioPlaybackState(
                        activeRecordingId = recordingId,
                        isPreparing = false,
                        isPlaying = true,
                        positionMs = 0,
                        durationMs = mp.duration.coerceAtLeast(0)
                    )
                    startProgressUpdates()
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = 0
                    )
                }
                setOnErrorListener { _, _, _ ->
                    stopAndRelease()
                    _state.value = AudioPlaybackState(
                        activeRecordingId = recordingId,
                        errorMessage = "ऑडियो चलाने में त्रुटि हुई।"
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            stopAndRelease()
            _state.value = AudioPlaybackState(
                activeRecordingId = recordingId,
                errorMessage = "रिकॉर्डिंग लिंक मान्य नहीं है।"
            )
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = runCatching { mp.currentPosition }.getOrDefault(0),
                        durationMs = runCatching { mp.duration }.getOrDefault(0)
                    )
                }
                delay(350L)
            }
        }
    }

    fun stopAndRelease() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.reset()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }
}
