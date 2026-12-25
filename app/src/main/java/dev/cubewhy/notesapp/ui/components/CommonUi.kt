package dev.cubewhy.notesapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.AppPreferences
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.ui.theme.AmberPin
import java.io.File
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import dev.cubewhy.notesapp.data.NoteReference
import dev.cubewhy.notesapp.core.HomePreviewTextColor

@Composable
fun SwipeableSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { snackbarData ->
        val dismissState = rememberSwipeToDismissBoxState()
        LaunchedEffect(snackbarData) {
            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }
        }
        LaunchedEffect(dismissState.currentValue) {
            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                snackbarData.dismiss()
            }
        }
        SwipeToDismissBox(
            state = dismissState,
            backgroundContent = {},
            content = {
                Snackbar(
                    snackbarData = snackbarData,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                    dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(52.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    body: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteSummaryCard(
    note: NoteSummary,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isGrid: Boolean,
    resolveAttachmentFile: (NoteAttachment) -> File,
    onClick: () -> Unit,
    noteFontSizeSp: Int = AppPreferences.DEFAULT_HOME_FONT_SIZE_SP,
    previewMaxLines: Int = AppPreferences.DEFAULT_PREVIEW_MAX_LINES,
    previewTextColor: HomePreviewTextColor = HomePreviewTextColor.ON_SURFACE_VARIANT,
    showDeletedTimestamp: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(160),
        label = "cardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(160),
        label = "cardBorder"
    )
    val border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor)
    val hasTitle = note.title.isNotBlank()
    val hasDays = note.daysEntries.isNotEmpty()
    val hasBody = note.bodyPreview.isNotBlank()
    val showCornerBadge = isSelectionMode || note.isPinned
    val badgeClearance = if (showCornerBadge) 28.dp else 0.dp
    val thumbnailFile = remember(note.firstImageAttachment) {
        note.firstImageAttachment?.let(resolveAttachmentFile)
    }
    val topElementIsImage = !hasTitle && !hasDays && !hasBody && thumbnailFile != null && thumbnailFile.exists()

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val titleFontSp = (noteFontSizeSp + 2).sp
                val titleLineHeightSp = ((noteFontSizeSp + 2) * 1.35f).sp
                val bodyFontSp = noteFontSizeSp.sp
                val bodyLineHeightSp = (noteFontSizeSp * 1.42f).sp

                if (hasTitle) {
                    Text(
                        text = note.title.trim(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = titleFontSp,
                            lineHeight = titleLineHeightSp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (isGrid) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = badgeClearance)
                    )
                }

                if (hasDays) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        note.daysEntries.forEachIndexed { index, entry ->
                            DaysBadge(
                                entry = entry,
                                modifier = Modifier.padding(
                                    end = if (!hasTitle && index == 0) badgeClearance else 0.dp
                                )
                            )
                        }
                    }
                }

                if (hasBody) {
                    val baseBodyColor = when (previewTextColor) {
                        HomePreviewTextColor.ON_SURFACE_VARIANT -> MaterialTheme.colorScheme.onSurfaceVariant
                        HomePreviewTextColor.ON_SURFACE -> MaterialTheme.colorScheme.onSurface
                        HomePreviewTextColor.PRIMARY -> MaterialTheme.colorScheme.primary
                        HomePreviewTextColor.SECONDARY -> MaterialTheme.colorScheme.secondary
                        HomePreviewTextColor.TERTIARY -> MaterialTheme.colorScheme.tertiary
                    }
                    val doneBodyColor = baseBodyColor.copy(alpha = 0.58f)
                    val annotatedPreview = remember(note.bodyPreview, doneBodyColor) {
                        buildAnnotatedString {
                            val lines = note.bodyPreview.split("\n")
                            lines.forEachIndexed { index, line ->
                                if (index > 0) append('\n')
                                if (line.startsWith("☑ ")) {
                                    append("☑ ")
                                    val start = length
                                    append(line.removePrefix("☑ "))
                                    addStyle(
                                        style = SpanStyle(
                                            color = doneBodyColor,
                                            textDecoration = TextDecoration.LineThrough
                                        ),
                                        start = start,
                                        end = length
                                    )
                                } else {
                                    append(line)
                                }
                            }
                        }
                    }
                    Text(
                        text = annotatedPreview,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = bodyFontSp,
                            lineHeight = bodyLineHeightSp
                        ),
                        color = baseBodyColor,
                        maxLines = previewMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (!hasTitle && !hasDays) badgeClearance else 0.dp)
                    )
                }

                if (note.references.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        note.references.forEach { ref ->
                            val isMissing = ref.isTargetMissing
                            val labelText = when {
                                isMissing -> stringResource(R.string.editor_ref_missing)
                                ref.targetTitle.isNotBlank() -> ref.targetTitle
                                ref.isTargetInTrash && ref.targetPreview.isNotBlank() ->
                                    "${stringResource(R.string.editor_ref_in_trash)} · ${ref.targetPreview}"
                                ref.isTargetInTrash -> stringResource(R.string.editor_ref_in_trash)
                                ref.targetPreview.isNotBlank() -> ref.targetPreview
                                else -> stringResource(R.string.editor_ref_untitled)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isMissing) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isMissing) Icons.Outlined.Link else Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = if (isMissing) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = labelText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMissing) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (thumbnailFile != null && thumbnailFile.exists()) {
                    AsyncImage(
                        model = thumbnailFile,
                        contentDescription = note.firstImageAttachment?.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isGrid) Modifier.aspectRatio(1.4f) else Modifier.height(140.dp))
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (note.todoTotal > 0) {
                        MetaChip(
                            icon = Icons.Outlined.CheckCircle,
                            text = stringResource(R.string.note_preview_todo_progress, note.todoDone, note.todoTotal)
                        )
                    }
                    if (note.imageCount > 0) {
                        MetaChip(
                            icon = Icons.Outlined.Image,
                            text = "${note.imageCount}"
                        )
                    }
                    if (note.audioCount > 0) {
                        MetaChip(
                            icon = Icons.Outlined.GraphicEq,
                            text = "${note.audioCount}"
                        )
                    }
                    val tsText = if (showDeletedTimestamp && note.deletedAt != null) {
                        stringResource(R.string.trash_deleted_on, DateUtils.formatDateTime(note.deletedAt))
                    } else {
                        DateUtils.formatShortDate(note.createdAt)
                    }
                    Text(
                        text = tsText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            if (showCornerBadge) {
                if (topElementIsImage) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 12.dp, end = 12.dp)
                    ) {
                        Box(modifier = Modifier.padding(4.dp)) {
                            CardCornerBadge(isSelectionMode = isSelectionMode, isSelected = isSelected)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 14.dp, end = 14.dp)
                    ) {
                        CardCornerBadge(isSelectionMode = isSelectionMode, isSelected = isSelected)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardCornerBadge(
    isSelectionMode: Boolean,
    isSelected: Boolean
) {
    if (isSelectionMode) {
        Icon(
            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            },
            modifier = Modifier.size(20.dp)
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.PushPin,
            contentDescription = stringResource(R.string.section_pinned),
            tint = AmberPin,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun MetaChip(
    icon: ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
