package dev.cubewhy.notesapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.media.VoiceRecorder
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun VoiceRecorderDialog(
    onSaved: (File) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var amplitude by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.discard()
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsedMs = recorder.elapsedMs
            amplitude = recorder.maxAmplitudeNormalized()
            delay(80L)
        }
    }

    AlertDialog(
        onDismissRequest = {
            recorder.discard()
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.editor_recording_title)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = DateUtils.formatDuration(elapsedMs),
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(36.dp)
                ) {
                    val bars = 12
                    repeat(bars) { index ->
                        val weight = 1f - kotlin.math.abs(index - (bars - 1) / 2f) / ((bars - 1) / 2f + 1f)
                        val level = if (isRecording) (0.15f + amplitude * weight * 1.4f).coerceIn(0.15f, 1f) else 0.12f
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height((32f * level).dp)
                                .background(
                                    color = if (isRecording) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                }
                if (isRecording) {
                    Text(
                        text = stringResource(R.string.editor_recording_in_progress),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isRecording) {
                        recorder.start()
                            .onSuccess { isRecording = true }
                            .onFailure {
                                onError(resources.getString(R.string.editor_recording_failed))
                                onDismiss()
                            }
                    } else {
                        isRecording = false
                        val file = recorder.stopAndKeep()
                        if (file != null) {
                            onSaved(file)
                        } else {
                            onError(resources.getString(R.string.editor_recording_failed))
                            onDismiss()
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(
                        if (isRecording) R.string.editor_recording_stop_save
                        else R.string.editor_recording_start
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    recorder.discard()
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.editor_recording_discard))
            }
        }
    )
}
