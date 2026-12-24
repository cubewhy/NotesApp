package dev.cubewhy.notesapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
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
    onRename: ((String) -> Unit)? = null,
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

    val haptic = LocalHapticFeedback.current
    var lastHapticSecond by remember(attachment.id) { mutableStateOf<Long?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var pendingSeekTargetMs by remember(attachment.id) { mutableStateOf<Long?>(null) }

    LaunchedEffect(playbackState.positionMs, isActive, pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        if (!isActive || kotlin.math.abs(playbackState.positionMs - target) <= 500L) {
            pendingSeekTargetMs = null
        }
    }

    LaunchedEffect(pendingSeekTargetMs) {
        if (pendingSeekTargetMs != null) {
            kotlinx.coroutines.delay(1000L)
            pendingSeekTargetMs = null
        }
    }

    val effectivePositionMs = when {
        isScrubbing -> (scrubFraction * totalDurationMs).toLong()
        pendingSeekTargetMs != null && isActive -> pendingSeekTargetMs!!
        isActive -> playbackState.positionMs.coerceAtMost(totalDurationMs.coerceAtLeast(playbackState.positionMs))
        else -> 0L
    }
    val displayPositionMs = effectivePositionMs
    val sliderValue = if (isScrubbing) {
        scrubFraction
    } else if (totalDurationMs > 0L && isActive) {
        (effectivePositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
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
                    var isEditingTitle by remember { mutableStateOf(false) }
                    var titleDraft by remember(attachment.displayName) {
                        mutableStateOf(
                            TextFieldValue(
                                text = attachment.displayName,
                                selection = TextRange(attachment.displayName.length)
                            )
                        )
                    }
                    val focusRequester = remember { FocusRequester() }
                    val focusManager = LocalFocusManager.current
                    var hadFocus by remember { mutableStateOf(false) }

                    fun commitTitle() {
                        val trimmed = titleDraft.text.trim()
                        if (trimmed.isNotEmpty() && trimmed != attachment.displayName) {
                            onRename?.invoke(trimmed)
                        } else {
                            titleDraft = TextFieldValue(
                                text = attachment.displayName,
                                selection = TextRange(attachment.displayName.length)
                            )
                        }
                        isEditingTitle = false
                        hadFocus = false
                    }

                    LaunchedEffect(isEditingTitle) {
                        if (isEditingTitle) {
                            focusRequester.requestFocus()
                        }
                    }

                    val pendingSaveOnDispose = remember { arrayOf<(() -> Unit)?>(null) }
                    pendingSaveOnDispose[0] = {
                        if (isEditingTitle) {
                            val trimmed = titleDraft.text.trim()
                            if (trimmed.isNotEmpty() && trimmed != attachment.displayName) {
                                onRename?.invoke(trimmed)
                            }
                        }
                    }

                    BackHandler(enabled = isEditingTitle && onRename != null) {
                        commitTitle()
                        focusManager.clearFocus()
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            pendingSaveOnDispose[0]?.invoke()
                        }
                    }

                    if (isEditingTitle && onRename != null) {
                        BasicTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleSmall.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    commitTitle()
                                    focusManager.clearFocus()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        hadFocus = true
                                    } else if (hadFocus) {
                                        commitTitle()
                                    }
                                }
                        )
                    } else {
                        var titleLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                        Text(
                            text = attachment.displayName.ifBlank { stringResource(R.string.audio_default_title) },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { titleLayoutResult = it },
                            modifier = if (onRename != null) {
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(attachment.displayName) {
                                        detectTapGestures { tapOffset ->
                                            val rawOffset = titleLayoutResult?.getOffsetForPosition(tapOffset)
                                                ?: attachment.displayName.length
                                            val cursorOffset = rawOffset.coerceIn(0, attachment.displayName.length)
                                            titleDraft = TextFieldValue(
                                                text = attachment.displayName,
                                                selection = TextRange(cursorOffset)
                                            )
                                            isEditingTitle = true
                                        }
                                    }
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        )
                    }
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

            val sliderState = remember(isActive, totalDurationMs) {
                androidx.compose.material3.SliderState(
                    value = sliderValue,
                    steps = 0,
                    trackRange = 0f..1f
                )
            }
            if (!isScrubbing && sliderState.value != sliderValue) {
                sliderState.value = sliderValue
            }
            Slider(
                state = sliderState,
                onValueChange = { value ->
                    sliderState.value = value
                    if (isActive && totalDurationMs > 0L) {
                        val targetSecond = (value * totalDurationMs).toLong() / 1000L
                        if (!isScrubbing || lastHapticSecond != targetSecond) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticSecond = targetSecond
                        }
                        isScrubbing = true
                        scrubFraction = value
                    }
                },
                onValueChangeFinished = {
                    if (isScrubbing && isActive && totalDurationMs > 0L) {
                        val targetMs = (scrubFraction * totalDurationMs).toLong()
                        pendingSeekTargetMs = targetMs
                        onSeekTo(targetMs)
                    }
                    isScrubbing = false
                    lastHapticSecond = null
                },
                enabled = isActive && totalDurationMs > 0L,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
