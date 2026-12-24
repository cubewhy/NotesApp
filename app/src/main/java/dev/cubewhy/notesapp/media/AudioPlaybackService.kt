package dev.cubewhy.notesapp.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import dev.cubewhy.notesapp.MainActivity
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.notify.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class AudioPlaybackService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false

    private var currentKey: String? = null
    private var currentPath: String? = null
    private var currentTitle: String = ""
    private var durationMs: Long = 0L

    private val controller: AudioPlaybackController
        get() = (application as NotesApp).container.audioPlayback

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausePlayback()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> pausePlayback()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pausePlayback()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> mediaPlayer?.setVolume(0.3f, 0.3f)
            AudioManager.AUDIOFOCUS_GAIN -> mediaPlayer?.setVolume(1.0f, 1.0f)
        }
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        mediaSession = MediaSession(this, "NotesAudioSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resumePlayback()
                override fun onPause() = pausePlayback()
                override fun onStop() = stopAndShutdown()
                override fun onSeekTo(pos: Long) = seekPlayback(pos)
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val key = intent.getStringExtra(EXTRA_KEY) ?: return START_NOT_STICKY
                val path = intent.getStringExtra(EXTRA_FILE_PATH) ?: return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TITLE)
                    ?.ifBlank { getString(R.string.audio_default_title) }
                    ?: getString(R.string.audio_default_title)
                val knownDuration = intent.getLongExtra(EXTRA_DURATION_MS, 0L)
                startNewTrack(key, path, title, knownDuration)
            }
            ACTION_TOGGLE -> {
                val player = mediaPlayer
                if (player != null && player.isPlaying) pausePlayback() else resumePlayback()
            }
            ACTION_PAUSE -> pausePlayback()
            ACTION_SEEK -> {
                val pos = intent.getLongExtra(EXTRA_SEEK_POSITION_MS, 0L)
                seekPlayback(pos)
            }
            ACTION_STOP -> stopAndShutdown()
        }
        return START_NOT_STICKY
    }

    private fun startNewTrack(key: String, path: String, title: String, knownDuration: Long) {
        val file = File(path)
        if (!file.exists()) {
            controller.updateState {
                it.copy(error = getString(R.string.audio_playback_error))
            }
            stopAndShutdown()
            return
        }

        releasePlayer()
        currentKey = key
        currentPath = path
        currentTitle = title
        durationMs = knownDuration

        if (!requestAudioFocus()) {
            controller.updateState {
                AudioPlaybackState(
                    activeKey = key,
                    title = title,
                    filePath = path,
                    isPlaying = false,
                    durationMs = knownDuration
                )
            }
            return
        }

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(path)
            player.setOnCompletionListener {
                pausePlayback(atEnd = true)
            }
            player.setOnErrorListener { _, _, _ ->
                controller.updateState {
                    it.copy(isPlaying = false, error = getString(R.string.audio_playback_error))
                }
                stopAndShutdown()
                true
            }
            player.prepare()
            durationMs = player.duration.toLong().coerceAtLeast(knownDuration)
            mediaPlayer = player
            player.start()
            registerNoisyReceiver()

            updateMediaSessionMetadata()
            updatePlaybackState(isPlaying = true, positionMs = 0L)
            controller.updateState {
                AudioPlaybackState(
                    activeKey = key,
                    title = title,
                    filePath = path,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = durationMs
                )
            }
            startForegroundCompat(buildNotification(isPlaying = true))
            startProgressTicker()
        } catch (_: Exception) {
            player.release()
            mediaPlayer = null
            controller.updateState {
                it.copy(isPlaying = false, error = getString(R.string.audio_playback_error))
            }
            stopAndShutdown()
        }
    }

    private fun resumePlayback() {
        val player = mediaPlayer ?: return
        if (!requestAudioFocus()) return
        if (player.duration > 0 && player.currentPosition >= player.duration - 100) {
            player.seekTo(0)
        }
        player.start()
        registerNoisyReceiver()
        val pos = player.currentPosition.toLong()
        updatePlaybackState(isPlaying = true, positionMs = pos)
        controller.updateState {
            it.copy(isPlaying = true, positionMs = pos, durationMs = durationMs)
        }
        startForegroundCompat(buildNotification(isPlaying = true))
        startProgressTicker()
    }

    private fun pausePlayback(atEnd: Boolean = false) {
        val player = mediaPlayer ?: return
        progressJob?.cancel()
        if (player.isPlaying) {
            player.pause()
        }
        if (atEnd) {
            player.seekTo(0)
        }
        unregisterNoisyReceiver()
        val pos = if (atEnd) 0L else player.currentPosition.toLong()
        updatePlaybackState(isPlaying = false, positionMs = pos)
        controller.updateState {
            it.copy(isPlaying = false, positionMs = pos, durationMs = durationMs)
        }
        val notification = buildNotification(isPlaying = false)
        startForegroundCompat(notification)
        stopForeground(STOP_FOREGROUND_DETACH)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun seekPlayback(positionMs: Long) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(clamped.toInt())
        val playing = player.isPlaying
        updatePlaybackState(isPlaying = playing, positionMs = clamped)
        controller.updateState {
            it.copy(positionMs = clamped)
        }
    }

    private fun stopAndShutdown() {
        progressJob?.cancel()
        unregisterNoisyReceiver()
        abandonAudioFocus()
        releasePlayer()
        currentKey = null
        currentPath = null
        currentTitle = ""
        durationMs = 0L

        mediaSession?.setPlaybackState(
            PlaybackState.Builder()
                .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
                .build()
        )
        controller.updateState { AudioPlaybackState() }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = serviceScope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                if (!player.isPlaying) break
                val pos = player.currentPosition.toLong()
                controller.updateState { it.copy(positionMs = pos, durationMs = durationMs) }
                delay(50L.milliseconds)
            }
        }
    }

    private fun updateMediaSessionMetadata() {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            .build()
        mediaSession?.setMetadata(metadata)
    }

    private fun updatePlaybackState(isPlaying: Boolean, positionMs: Long) {
        val stateCode = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SEEK_TO
        val playbackState = PlaybackState.Builder()
            .setActions(actions)
            .setState(stateCode, positionMs, if (isPlaying) 1.0f else 0.0f)
            .build()
        mediaSession?.setPlaybackState(playbackState)
    }

    private fun buildNotification(isPlaying: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioPlaybackService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AudioPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isPlaying) getString(R.string.audio_pause) else getString(R.string.audio_play)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NotificationChannels.AUDIO_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(mediaSession?.sessionToken)
            .setShowActionsInCompactView(0, 1)

        return builder
            .setSmallIcon(R.drawable.ic_stat_audio)
            .setContentTitle(currentTitle.ifBlank { getString(R.string.audio_default_title) })
            .setContentText(getString(R.string.app_name))
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, toggleIcon),
                    toggleLabel,
                    toggleIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        this,
                        android.R.drawable.ic_menu_close_clear_cancel
                    ),
                    getString(R.string.audio_stop),
                    stopIntent
                ).build()
            )
            .setStyle(mediaStyle)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(becomingNoisyReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(becomingNoisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun releasePlayer() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            player.release()
        }
        mediaPlayer = null
    }

    override fun onDestroy() {
        progressJob?.cancel()
        unregisterNoisyReceiver()
        abandonAudioFocus()
        releasePlayer()
        mediaSession?.release()
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 4102
        const val ACTION_PLAY = "dev.cubewhy.notesapp.audio.PLAY"
        const val ACTION_TOGGLE = "dev.cubewhy.notesapp.audio.TOGGLE"
        const val ACTION_PAUSE = "dev.cubewhy.notesapp.audio.PAUSE"
        const val ACTION_SEEK = "dev.cubewhy.notesapp.audio.SEEK"
        const val ACTION_STOP = "dev.cubewhy.notesapp.audio.STOP"

        const val EXTRA_KEY = "extra_key"
        const val EXTRA_FILE_PATH = "extra_file_path"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DURATION_MS = "extra_duration_ms"
        const val EXTRA_SEEK_POSITION_MS = "extra_seek_position_ms"
    }
}
