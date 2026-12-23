package dev.cubewhy.notesapp.media

data class AudioPlaybackState(
    val activeKey: String? = null,
    val title: String = "",
    val filePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)
