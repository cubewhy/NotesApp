package dev.cubewhy.notesapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import android.content.res.Resources
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.DaysEntry
import dev.cubewhy.notesapp.data.DaysMode
import dev.cubewhy.notesapp.ui.editor.EditorCursorRestoration
import dev.cubewhy.notesapp.ui.editor.EditorFieldKeys
import dev.cubewhy.notesapp.ui.editor.EditorSelection
import dev.cubewhy.notesapp.ui.theme.DaysAccent
import dev.cubewhy.notesapp.ui.theme.DaysElapsedAccent

object DaysBadgeStyle {
    val CornerRadius = 10.dp
    val HorizontalPadding = 10.dp
    val VerticalPadding = 5.dp
    val IconSize = 15.dp
    val IconSpacing = 6.dp
    val FontSize = 12.sp
    const val ContainerAlpha = 0.14f
}

data class DaysBadgePresentation(
    val display: DateUtils.DaysDisplay,
    val text: String,
    val accentColor: Color,
    val containerColor: Color
)

fun resolveDaysAccentColor(
    display: DateUtils.DaysDisplay,
    todayColor: Color
): Color = when {
    display.isToday -> todayColor
    display.isCountUp -> DaysElapsedAccent
    else -> DaysAccent
}

fun resolveDaysBadgePresentation(
    resources: Resources,
    entry: DaysEntry,
    todayColor: Color
): DaysBadgePresentation {
    val display = DateUtils.resolveDaysDisplay(resources, entry.targetEpochDay, DaysMode.AUTO)
    val accent = resolveDaysAccentColor(display, todayColor)
    val trimmedLabel = entry.label.trim()
    val text = if (trimmedLabel.isNotEmpty()) {
        "$trimmedLabel · ${display.primaryText}"
    } else {
        display.primaryText
    }
    return DaysBadgePresentation(
        display = display,
        text = text,
        accentColor = accent,
        containerColor = accent.copy(alpha = DaysBadgeStyle.ContainerAlpha)
    )
}

@Composable
fun DaysBadge(
    entry: DaysEntry,
    modifier: Modifier = Modifier
) {
    val resources = LocalResources.current
    val todayColor = MaterialTheme.colorScheme.primary
    val presentation = remember(entry.targetEpochDay, entry.label, resources, todayColor) {
        resolveDaysBadgePresentation(resources, entry, todayColor)
    }

    Surface(
        shape = RoundedCornerShape(DaysBadgeStyle.CornerRadius),
        color = presentation.containerColor,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = DaysBadgeStyle.HorizontalPadding,
                vertical = DaysBadgeStyle.VerticalPadding
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = presentation.accentColor,
                modifier = Modifier.size(DaysBadgeStyle.IconSize)
            )
            Spacer(Modifier.width(DaysBadgeStyle.IconSpacing))
            Text(
                text = presentation.text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = presentation.accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditableDaysCard(
    entry: DaysEntry,
    dragHandleModifier: Modifier? = null,
    isDragging: Boolean = false,
    labelVisualTransformation: VisualTransformation = VisualTransformation.None,
    cursorRestoration: EditorCursorRestoration? = null,
    onLabelChange: ((label: String, selectionBefore: EditorSelection, selectionAfter: EditorSelection) -> Unit)? = null,
    onChange: (DaysEntry) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resources = LocalResources.current
    val display = remember(entry.targetEpochDay, resources) {
        DateUtils.resolveDaysDisplay(resources, entry.targetEpochDay, DaysMode.AUTO)
    }
    val isPastDate = display.isCountUp
    val accent = resolveDaysAccentColor(display, MaterialTheme.colorScheme.primary)

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val labelFieldKey = remember(entry.id) { EditorFieldKeys.daysKey(entry.id) }
    val labelFocusRequester = remember { FocusRequester() }
    var labelFieldValue by remember(entry.id) {
        mutableStateOf(
            TextFieldValue(
                text = entry.label,
                selection = TextRange(entry.label.length)
            )
        )
    }
    var lastAppliedRevision by remember(entry.id) { mutableLongStateOf(0L) }

    LaunchedEffect(entry.label, cursorRestoration) {
        if (cursorRestoration != null &&
            cursorRestoration.revision != lastAppliedRevision &&
            cursorRestoration.cursor.fieldKey == labelFieldKey
        ) {
            lastAppliedRevision = cursorRestoration.revision
            val clamped = cursorRestoration.cursor.selection.clamped(entry.label.length)
            labelFieldValue = TextFieldValue(
                text = entry.label,
                selection = TextRange(clamped.start, clamped.end),
                composition = null
            )
            runCatching { labelFocusRequester.requestFocus() }
        } else if (labelFieldValue.text != entry.label) {
            val clamped = labelFieldValue.selection.end.coerceIn(0, entry.label.length)
            labelFieldValue = TextFieldValue(
                text = entry.label,
                selection = TextRange(clamped),
                composition = null
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (dragHandleModifier != null) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = stringResource(R.string.editor_move_up),
                        tint = if (isDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = dragHandleModifier
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = display.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = display.secondaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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

            OutlinedTextField(
                value = labelFieldValue,
                onValueChange = { next ->
                    val previous = labelFieldValue
                    labelFieldValue = next
                    if (previous.text != next.text) {
                        if (onLabelChange != null) {
                            onLabelChange(
                                next.text,
                                EditorSelection(previous.selection.start, previous.selection.end),
                                EditorSelection(next.selection.start, next.selection.end)
                            )
                        } else {
                            onChange(entry.copy(label = next.text, mode = DaysMode.AUTO))
                        }
                    }
                },
                placeholder = { Text(stringResource(R.string.days_label_hint)) },
                singleLine = true,
                visualTransformation = labelVisualTransformation,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(labelFocusRequester),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(DateUtils.formatEpochDay(entry.targetEpochDay))
                }

                if (!isPastDate && entry.notifyEnabled) {
                    FilterChip(
                        selected = true,
                        onClick = { showTimePicker = true },
                        label = { Text(DateUtils.formatTime(entry.notifyHour, entry.notifyMinute)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            if (!isPastDate) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (entry.notifyEnabled) {
                                Icons.Outlined.NotificationsActive
                            } else {
                                Icons.Outlined.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (entry.notifyEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.days_notify_toggle),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = entry.notifyEnabled,
                        onCheckedChange = { onChange(entry.copy(notifyEnabled = it, mode = DaysMode.AUTO)) }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.epochDayToUtcMillis(entry.targetEpochDay)
        )
        val datePickerHaptic = LocalHapticFeedback.current
        var lastSelectedDateMillis by remember { mutableStateOf(state.selectedDateMillis) }
        LaunchedEffect(state.selectedDateMillis) {
            if (state.selectedDateMillis != lastSelectedDateMillis) {
                datePickerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastSelectedDateMillis = state.selectedDateMillis
            }
        }
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val pickedEpochDay = DateUtils.utcMillisToEpochDay(millis)
                            val pickedIsPast = pickedEpochDay < DateUtils.todayEpochDay()
                            onChange(
                                entry.copy(
                                    targetEpochDay = pickedEpochDay,
                                    mode = DaysMode.AUTO,
                                    notifyEnabled = if (pickedIsPast) false else entry.notifyEnabled
                                )
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = entry.notifyHour,
            initialMinute = entry.notifyMinute,
            is24Hour = true
        )
        val timePickerHaptic = LocalHapticFeedback.current
        var lastHour by remember { mutableStateOf(state.hour) }
        var lastMinute by remember { mutableStateOf(state.minute) }
        LaunchedEffect(state.hour, state.minute) {
            if (state.hour != lastHour || state.minute != lastMinute) {
                timePickerHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastHour = state.hour
                lastMinute = state.minute
            }
        }
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.days_notify_time)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChange(
                            entry.copy(
                                notifyHour = state.hour,
                                notifyMinute = state.minute,
                                mode = DaysMode.AUTO
                            )
                        )
                        showTimePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
