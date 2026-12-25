package dev.cubewhy.notesapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as gridItems
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.data.NoteType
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
import dev.cubewhy.notesapp.core.HomePreviewTextColor

@Composable
fun HomeScreen(
    notes: List<NoteSummary>,
    searchQuery: String,
    daysOnlyFilter: Boolean,
    viewMode: ViewMode,
    homeFontSizeSp: Int,
    previewMaxLines: Int,
    homePreviewTextColor: HomePreviewTextColor = HomePreviewTextColor.ON_SURFACE_VARIANT,
    listState: LazyListState,
    gridState: LazyStaggeredGridState,
    selectedIds: Set<String>,
    onSearchQueryChange: (String) -> Unit,
    onToggleDaysOnlyFilter: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNoteClick: (String) -> Unit,
    onCreateNote: (NoteType) -> Unit,
    onSelectionChange: (Set<String>) -> Unit,
    onCopySelected: () -> Unit,
    onTogglePinSelected: (Boolean) -> Unit,
    onTrashSelected: () -> Unit,
    onDeleteSelectedForever: () -> Unit,
    resolveAttachmentFile: (NoteAttachment) -> File
) {
    val isSelectionMode = selectedIds.isNotEmpty()
    var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }

    val pinnedNotes = remember(notes) { notes.filter { it.isPinned } }
    val otherNotes = remember(notes) { notes.filterNot { it.isPinned } }
    val orderedNoteIds = remember(pinnedNotes, otherNotes) {
        buildList(pinnedNotes.size + otherNotes.size) {
            pinnedNotes.forEach { add(it.id) }
            otherNotes.forEach { add(it.id) }
        }
    }
    val allSelectedPinned = remember(selectedIds, notes) {
        selectedIds.isNotEmpty() && notes.filter { it.id in selectedIds }.all { it.isPinned }
    }

    val indexTimestamps = remember(pinnedNotes, otherNotes) {
        buildList {
            if (pinnedNotes.isNotEmpty()) {
                add(pinnedNotes.first().createdAt)
                pinnedNotes.forEach { add(it.createdAt) }
            }
            if (otherNotes.isNotEmpty()) {
                if (pinnedNotes.isNotEmpty()) add(otherNotes.first().createdAt)
                otherNotes.forEach { add(it.createdAt) }
            }
        }
    }

    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var isSearchFocused by remember { mutableStateOf(false) }

    BackHandler(
        enabled = (searchQuery.isNotEmpty() || isSearchFocused) &&
            !isImeVisible &&
            !isSelectionMode &&
            !fabMenuExpanded
    ) {
        if (searchQuery.isNotEmpty()) {
            onSearchQueryChange("")
        }
        focusManager.clearFocus()
    }

    BackHandler(enabled = fabMenuExpanded) {
        fabMenuExpanded = false
    }

    BackHandler(enabled = isSelectionMode) {
        onSelectionChange(emptySet())
    }

    Scaffold(
        topBar = {
            HomeHeader(
                query = searchQuery,
                daysOnly = daysOnlyFilter,
                isSelectionMode = isSelectionMode,
                selectedCount = selectedIds.size,
                allSelectedPinned = allSelectedPinned,
                onSearchFocusChange = { isSearchFocused = it },
                onQueryChange = onSearchQueryChange,
                onToggleDaysOnly = onToggleDaysOnlyFilter,
                onOpenDrawer = onOpenDrawer,
                onClearSelection = { onSelectionChange(emptySet()) },
                onToggleSelectAll = {
                    val allIds = notes.map { it.id }.toSet()
                    onSelectionChange(if (selectedIds.size == allIds.size) emptySet() else allIds)
                },
                onCopySelected = onCopySelected,
                onTogglePinSelected = { onTogglePinSelected(!allSelectedPinned) },
                onTrashSelected = onTrashSelected,
                onLongPressTrashSelected = { showPermanentDeleteConfirm = true }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = notes.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "homeContentState",
                modifier = Modifier.fillMaxSize()
            ) { isEmpty ->
                if (isEmpty) {
                    val hasFilter = searchQuery.isNotBlank() || daysOnlyFilter
                    Box(modifier = Modifier.fillMaxSize()) {
                        EmptyState(
                            icon = if (hasFilter) Icons.Outlined.Search else Icons.Outlined.Description,
                            title = stringResource(
                                if (hasFilter) R.string.empty_search_title else R.string.empty_notes_title
                            ),
                            subtitle = stringResource(
                                if (hasFilter) R.string.empty_search_subtitle else R.string.empty_notes_subtitle
                            ),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                } else if (viewMode == ViewMode.LIST) {
                    val dragContainer = rememberListDragSelectContainer(listState)
                    val scrollAdapter = rememberListFastScrollAdapter(listState) { idx ->
                        indexTimestamps.getOrNull(idx)?.let { DateUtils.formatShortDate(it) }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 6.dp,
                                bottom = 140.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .dragSelect(
                                    container = dragContainer,
                                    orderedKeys = orderedNoteIds,
                                    selectedIds = selectedIds,
                                    onSelectionChange = {
                                        fabMenuExpanded = false
                                        onSelectionChange(it)
                                    }
                                )
                        ) {
                            if (pinnedNotes.isNotEmpty()) {
                                item(key = "header_pinned") {
                                    SectionLabel(
                                        text = stringResource(R.string.section_pinned),
                                        modifier = Modifier.animateItem()
                                    )
                                }
                                listItems(pinnedNotes, key = { it.id }) { note ->
                                    NoteSummaryCard(
                                        note = note,
                                        isSelected = note.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        isGrid = false,
                                        noteFontSizeSp = homeFontSizeSp,
                                        previewMaxLines = previewMaxLines,
                                        previewTextColor = homePreviewTextColor,
                                        resolveAttachmentFile = resolveAttachmentFile,
                                        onClick = {
                                            fabMenuExpanded = false
                                            if (isSelectionMode) {
                                                onSelectionChange(toggleId(selectedIds, note.id))
                                            } else {
                                                onNoteClick(note.id)
                                            }
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }

                            if (otherNotes.isNotEmpty()) {
                                if (pinnedNotes.isNotEmpty()) {
                                    item(key = "header_others") {
                                        SectionLabel(
                                            text = stringResource(R.string.section_others),
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                                listItems(otherNotes, key = { it.id }) { note ->
                                    NoteSummaryCard(
                                        note = note,
                                        isSelected = note.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        isGrid = false,
                                        noteFontSizeSp = homeFontSizeSp,
                                        previewMaxLines = previewMaxLines,
                                        previewTextColor = homePreviewTextColor,
                                        resolveAttachmentFile = resolveAttachmentFile,
                                        onClick = {
                                            fabMenuExpanded = false
                                            if (isSelectionMode) {
                                                onSelectionChange(toggleId(selectedIds, note.id))
                                            } else {
                                                onNoteClick(note.id)
                                            }
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }

                        DateFastScrollbar(
                            adapter = scrollAdapter,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(bottom = 12.dp)
                        )
                    }
                } else {
                    val dragContainer = rememberGridDragSelectContainer(gridState)
                    val scrollAdapter = rememberGridFastScrollAdapter(gridState) { idx ->
                        indexTimestamps.getOrNull(idx)?.let { DateUtils.formatShortDate(it) }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = StaggeredGridCells.Fixed(2),
                            contentPadding = PaddingValues(
                                start = 14.dp,
                                end = 14.dp,
                                top = 6.dp,
                                bottom = 140.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .dragSelect(
                                    container = dragContainer,
                                    orderedKeys = orderedNoteIds,
                                    selectedIds = selectedIds,
                                    rangeSelect = false,
                                    onSelectionChange = {
                                        fabMenuExpanded = false
                                        onSelectionChange(it)
                                    }
                                )
                        ) {
                            if (pinnedNotes.isNotEmpty()) {
                                item(
                                    key = "header_pinned",
                                    span = StaggeredGridItemSpan.FullLine
                                ) {
                                    SectionLabel(
                                        text = stringResource(R.string.section_pinned),
                                        modifier = Modifier.animateItem()
                                    )
                                }
                                gridItems(pinnedNotes, key = { it.id }) { note ->
                                    NoteSummaryCard(
                                        note = note,
                                        isSelected = note.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        isGrid = true,
                                        noteFontSizeSp = homeFontSizeSp,
                                        previewMaxLines = previewMaxLines,
                                        previewTextColor = homePreviewTextColor,
                                        resolveAttachmentFile = resolveAttachmentFile,
                                        onClick = {
                                            fabMenuExpanded = false
                                            if (isSelectionMode) {
                                                onSelectionChange(toggleId(selectedIds, note.id))
                                            } else {
                                                onNoteClick(note.id)
                                            }
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }

                            if (otherNotes.isNotEmpty()) {
                                if (pinnedNotes.isNotEmpty()) {
                                    item(
                                        key = "header_others",
                                        span = StaggeredGridItemSpan.FullLine
                                    ) {
                                        SectionLabel(
                                            text = stringResource(R.string.section_others),
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                                gridItems(otherNotes, key = { it.id }) { note ->
                                    NoteSummaryCard(
                                        note = note,
                                        isSelected = note.id in selectedIds,
                                        isSelectionMode = isSelectionMode,
                                        isGrid = true,
                                        noteFontSizeSp = homeFontSizeSp,
                                        previewMaxLines = previewMaxLines,
                                        previewTextColor = homePreviewTextColor,
                                        resolveAttachmentFile = resolveAttachmentFile,
                                        onClick = {
                                            fabMenuExpanded = false
                                            if (isSelectionMode) {
                                                onSelectionChange(toggleId(selectedIds, note.id))
                                            } else {
                                                onNoteClick(note.id)
                                            }
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }

                        DateFastScrollbar(
                            adapter = scrollAdapter,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(bottom = 12.dp)
                        )
                    }
                }
            }

            if (!isSelectionMode) {
                ExpressiveCreateFabMenu(
                    expanded = fabMenuExpanded,
                    onExpandedChange = { fabMenuExpanded = it },
                    onCreateNote = { type ->
                        fabMenuExpanded = false
                        onCreateNote(type)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                )
            }
        }
    }

    if (showPermanentDeleteConfirm && selectedIds.isNotEmpty()) {
        ConfirmActionDialog(
            title = stringResource(R.string.trash_delete_selected_title),
            body = stringResource(R.string.trash_delete_selected_body, selectedIds.size),
            confirmLabel = stringResource(R.string.action_delete_forever),
            destructive = true,
            onConfirm = {
                showPermanentDeleteConfirm = false
                onDeleteSelectedForever()
            },
            onDismiss = { showPermanentDeleteConfirm = false }
        )
    }
}

@Composable
private fun ExpressiveCreateFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCreateNote: (NoteType) -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange
            ) {
                val imageVector by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(imageVector),
                    contentDescription = stringResource(
                        if (expanded) R.string.cd_close else R.string.fab_new_note
                    ),
                    modifier = Modifier.animateIcon(checkedProgress = { checkedProgress })
                )
            }
        }
    ) {
        FloatingActionButtonMenuItem(
            onClick = { onCreateNote(NoteType.DAYS) },
            icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
            text = { Text(stringResource(R.string.fab_new_days)) }
        )
        FloatingActionButtonMenuItem(
            onClick = { onCreateNote(NoteType.TODO) },
            icon = { Icon(Icons.Rounded.CheckBox, contentDescription = null) },
            text = { Text(stringResource(R.string.fab_new_todo)) }
        )
        FloatingActionButtonMenuItem(
            onClick = { onCreateNote(NoteType.NOTE) },
            icon = { Icon(Icons.Rounded.Description, contentDescription = null) },
            text = { Text(stringResource(R.string.fab_new_note)) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeHeader(
    query: String,
    daysOnly: Boolean,
    isSelectionMode: Boolean,
    selectedCount: Int,
    allSelectedPinned: Boolean,
    onSearchFocusChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleDaysOnly: () -> Unit,
    onOpenDrawer: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onCopySelected: () -> Unit,
    onTogglePinSelected: () -> Unit,
    onTrashSelected: () -> Unit,
    onLongPressTrashSelected: () -> Unit
) {
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptics = LocalHapticFeedback.current
    val filterRowAlpha by animateFloatAsState(
        targetValue = if (isSelectionMode) 0.45f else 1f,
        animationSpec = tween(150),
        label = "filterRowAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (isSelectionMode) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            AnimatedContent(
                targetState = isSelectionMode,
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                label = "headerBarMode"
            ) { selecting ->
                if (selecting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close)
                            )
                        }
                        Text(
                            text = stringResource(R.string.selected_count, selectedCount),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onToggleSelectAll) {
                            Icon(
                                imageVector = Icons.Outlined.SelectAll,
                                contentDescription = stringResource(R.string.action_select_all)
                            )
                        }
                        IconButton(onClick = onCopySelected) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.action_copy)
                            )
                        }
                        IconButton(onClick = onTogglePinSelected) {
                            Icon(
                                imageVector = if (allSelectedPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = stringResource(
                                    if (allSelectedPinned) R.string.action_unpin else R.string.action_pin
                                )
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTrashSelected,
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongPressTrashSelected()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_move_to_trash)
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.cd_open_drawer)
                            )
                        }
                        TextField(
                            value = query,
                            onValueChange = onQueryChange,
                            placeholder = { Text(stringResource(R.string.search_placeholder)) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { onSearchFocusChange(it.isFocused) }
                        )
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_close)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    searchFocusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.search_placeholder),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Keep filter chip row mounted so entering selection mode never shifts the note list vertically.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.alpha(filterRowAlpha)
        ) {
            FilterChip(
                selected = daysOnly,
                enabled = !isSelectionMode,
                onClick = onToggleDaysOnly,
                label = { Text(stringResource(R.string.filter_days_only)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

internal fun toggleId(selected: Set<String>, id: String): Set<String> =
    if (id in selected) selected - id else selected + id
