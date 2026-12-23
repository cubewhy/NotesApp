package dev.cubewhy.notesapp.media

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AudioPlaybackController(private val context: Context) {
    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    internal fun updateState(transform: (AudioPlaybackState) -> AudioPlaybackState) {
        _state.update(transform)
    }

    fun togglePlay(key: String, filePath: String, title: String, knownDurationMs: Long = 0L) {
        val current = _state.value
        if (current.activeKey == key && current.filePath == filePath) {
            sendAction(AudioPlaybackService.ACTION_TOGGLE)
            return
        }
        val intent = Intent(context, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_PLAY
            putExtra(AudioPlaybackService.EXTRA_KEY, key)
            putExtra(AudioPlaybackService.EXTRA_FILE_PATH, filePath)
            putExtra(AudioPlaybackService.EXTRA_TITLE, title)
            putExtra(AudioPlaybackService.EXTRA_DURATION_MS, knownDurationMs)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun seekTo(positionMs: Long) {
        val intent = Intent(context, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_SEEK
            putExtra(AudioPlaybackService.EXTRA_SEEK_POSITION_MS, positionMs.coerceAtLeast(0L))
        }
        context.startService(intent)
    }

    fun stop() {
        if (_state.value.activeKey == null) return
        val intent = Intent(context, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun sendAction(action: String) {
        val intent = Intent(context, AudioPlaybackService::class.java).apply {
            this.action = action
        }
        context.startService(intent)
    }
}
