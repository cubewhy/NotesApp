package dev.cubewhy.notesapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as gridItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.data.ViewMode
import dev.cubewhy.notesapp.ui.components.ConfirmActionDialog
import dev.cubewhy.notesapp.ui.components.DateFastScrollbar
import dev.cubewhy.notesapp.ui.components.EmptyState
import dev.cubewhy.notesapp.ui.components.NoteSummaryCard
import dev.cubewhy.notesapp.ui.components.dragSelect
import dev.cubewhy.notesapp.ui.components.rememberGridDragSelectContainer
import dev.cubewhy.notesapp.ui.components.rememberGridFastScrollAdapter
import dev.cubewhy.notesapp.ui.components.rememberListDragSelectContainer
import dev.cubewhy.notesapp.ui.components.rememberListFastScrollAdapter
import java.io.File

@Composable
fun TrashScreen(
    notes: List<NoteSummary>,
    viewMode: ViewMode,
    homeFontSizeSp: Int,
    previewMaxLines: Int,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onRestoreSelected: () -> Unit,
    onDeleteSelectedForever: () -> Unit,
    onEmptyTrash: () -> Unit,
    onBack: () -> Unit,
    resolveAttachmentFile: (NoteAttachment) -> File
) {
    val isSelectionMode = selectedIds.isNotEmpty()
    val orderedNoteIds = remember(notes) { notes.map { it.id } }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = isSelectionMode) {
        onSelectionChange(emptySet())
    }

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        IconButton(onClick = { onSelectionChange(emptySet()) }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close)
                            )
                        }
                    },
                    title = { Text(stringResource(R.string.selected_count, selectedIds.size)) },
                    actions = {
                        IconButton(
                            onClick = {
                                val allIds = notes.map { it.id }.toSet()
                                onSelectionChange(if (selectedIds.size == allIds.size) emptySet() else allIds)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SelectAll,
                                contentDescription = stringResource(R.string.action_select_all)
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    title = { Text(stringResource(R.string.nav_trash)) },
                    actions = {
                        if (notes.isNotEmpty()) {
                            IconButton(onClick = { showEmptyConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = stringResource(R.string.action_empty_trash),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        TrashBottomAction(
                            icon = Icons.Default.RestoreFromTrash,
                            label = stringResource(R.string.action_restore),
                            tint = MaterialTheme.colorScheme.onSurface,
                            onClick = onRestoreSelected,
                            modifier = Modifier.weight(1f)
                        )
                        TrashBottomAction(
                            icon = Icons.Default.DeleteForever,
                            label = stringResource(R.string.action_delete_forever),
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            if (notes.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.DeleteOutline,
                    title = stringResource(R.string.trash_empty_title),
                    subtitle = stringResource(R.string.trash_empty_subtitle),
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (viewMode == ViewMode.LIST) {
                val listState = rememberLazyListState()
                val dragContainer = rememberListDragSelectContainer(listState)
                val scrollAdapter = rememberListFastScrollAdapter(listState) { idx ->
                    notes.getOrNull(idx)?.let { note ->
                        DateUtils.formatShortDate(note.deletedAt ?: note.updatedAt)
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelect(
                            container = dragContainer,
                            orderedKeys = orderedNoteIds,
                            selectedIds = selectedIds,
                            onSelectionChange = onSelectionChange
                        )
                ) {
                    listItems(notes, key = { it.id }) { note ->
                        NoteSummaryCard(
                            note = note,
                            isSelected = note.id in selectedIds,
                            isSelectionMode = isSelectionMode,
                            isGrid = false,
                            noteFontSizeSp = homeFontSizeSp,
                            previewMaxLines = previewMaxLines,
                            showDeletedTimestamp = true,
                            resolveAttachmentFile = resolveAttachmentFile,
                            onClick = { onSelectionChange(toggleId(selectedIds, note.id)) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                DateFastScrollbar(
                    adapter = scrollAdapter,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            } else {
                val gridState = rememberLazyStaggeredGridState()
                val dragContainer = rememberGridDragSelectContainer(gridState)
                val scrollAdapter = rememberGridFastScrollAdapter(gridState) { idx ->
                    notes.getOrNull(idx)?.let { note ->
                        DateUtils.formatShortDate(note.deletedAt ?: note.updatedAt)
                    }
                }

                LazyVerticalStaggeredGrid(
                    state = gridState,
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelect(
                            container = dragContainer,
                            orderedKeys = orderedNoteIds,
                            selectedIds = selectedIds,
                            rangeSelect = false,
                            onSelectionChange = onSelectionChange
                        )
                ) {
                    gridItems(notes, key = { it.id }) { note ->
                        NoteSummaryCard(
                            note = note,
                            isSelected = note.id in selectedIds,
                            isSelectionMode = isSelectionMode,
                            isGrid = true,
                            noteFontSizeSp = homeFontSizeSp,
                            previewMaxLines = previewMaxLines,
                            showDeletedTimestamp = true,
                            resolveAttachmentFile = resolveAttachmentFile,
                            onClick = { onSelectionChange(toggleId(selectedIds, note.id)) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                DateFastScrollbar(
                    adapter = scrollAdapter,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }
    }

    if (showEmptyConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.trash_empty_confirm_title),
            body = stringResource(R.string.trash_empty_confirm_body, notes.size),
            confirmLabel = stringResource(R.string.action_empty_trash),
            destructive = true,
            onConfirm = {
                showEmptyConfirm = false
                onEmptyTrash()
            },
            onDismiss = { showEmptyConfirm = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.trash_delete_selected_title),
            body = stringResource(R.string.trash_delete_selected_body, selectedIds.size),
            confirmLabel = stringResource(R.string.action_delete_forever),
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteSelectedForever()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun TrashBottomAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}