package dev.cubewhy.notesapp.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    val isRecording: Boolean
        get() = recorder != null

    val elapsedMs: Long
        get() = if (startedAtMs == 0L) 0L else (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)

    fun start(): Result<File> = runCatching {
        discard()
        val file = File(context.cacheDir, "voice_${UUID.randomUUID()}.m4a")
        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            instance.setAudioSource(MediaRecorder.AudioSource.MIC)
            instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            instance.setAudioEncodingBitRate(96_000)
            instance.setAudioSamplingRate(44_100)
            instance.setOutputFile(file.absolutePath)
            instance.prepare()
            instance.start()
            recorder = instance
            outputFile = file
            startedAtMs = System.currentTimeMillis()
            file
        } catch (e: Exception) {
            runCatching { instance.release() }
            if (file.exists()) file.delete()
            throw e
        }
    }

    fun maxAmplitudeNormalized(): Float {
        val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (raw / 32767f).coerceIn(0f, 1f)
    }

    fun stopAndKeep(): File? {
        val active = recorder ?: return null
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtMs = 0L

        val ok = runCatching {
            active.stop()
            true
        }.getOrDefault(false)
        runCatching { active.release() }

        return if (ok && file != null && file.exists() && file.length() > 0L) {
            file
        } else {
            file?.delete()
            null
        }
    }

    fun discard() {
        val active = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (active != null) {
            runCatching { active.stop() }
            runCatching { active.release() }
        }
        if (file != null && file.exists()) {
            file.delete()
        }
    }
}
