package dev.cubewhy.notesapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.media.AudioPlaybackState

@Composable
fun AudioPlayerCard(
    attachment: NoteAttachment,
    playbackState: AudioPlaybackState,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isActive = playbackState.activeKey == attachment.id
    val isPlaying = isActive && playbackState.isPlaying
    val totalDurationMs = if (isActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        attachment.durationMs
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val displayPositionMs = when {
        isScrubbing -> (scrubFraction * totalDurationMs).toLong()
        isActive -> playbackState.positionMs.coerceAtMost(totalDurationMs.coerceAtLeast(playbackState.positionMs))
        else -> 0L
    }
    val sliderValue = if (isScrubbing) {
        scrubFraction
    } else if (totalDurationMs > 0L && isActive) {
        (playbackState.positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = onTogglePlay,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.audio_pause else R.string.audio_play
                        ),
                        modifier = Modifier.padding(8.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attachment.displayName.ifBlank { stringResource(R.string.audio_default_title) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${DateUtils.formatDuration(displayPositionMs)} / ${DateUtils.formatDuration(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onRemove != null) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.editor_remove_block),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Slider(
                value = sliderValue,
                onValueChange = { value ->
                    if (isActive && totalDurationMs > 0L) {
                        isScrubbing = true
                        scrubFraction = value
                    }
                },
                onValueChangeFinished = {
                    if (isScrubbing && isActive && totalDurationMs > 0L) {
                        onSeekTo((scrubFraction * totalDurationMs).toLong())
                    }
                    isScrubbing = false
                },
                enabled = isActive && totalDurationMs > 0L,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
