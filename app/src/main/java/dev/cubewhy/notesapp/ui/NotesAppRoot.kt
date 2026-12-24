package dev.cubewhy.notesapp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.AppContainer
import dev.cubewhy.notesapp.core.AppInfo
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.DaysEntry
import dev.cubewhy.notesapp.data.NoteDetail
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.data.NoteType
import dev.cubewhy.notesapp.data.ReleaseInfo
import dev.cubewhy.notesapp.data.TodoItem
import dev.cubewhy.notesapp.data.UpdateChecker
import dev.cubewhy.notesapp.ui.components.SwipeableSnackbarHost
import dev.cubewhy.notesapp.ui.screens.AboutScreen
import dev.cubewhy.notesapp.ui.screens.EditorScreen
import dev.cubewhy.notesapp.ui.screens.HomeScreen
import dev.cubewhy.notesapp.ui.screens.SettingsScreen
import dev.cubewhy.notesapp.ui.screens.TrashScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import dev.cubewhy.notesapp.data.ViewMode

sealed class AppRoute {
    data object Home : AppRoute()
    data object Trash : AppRoute()
    data object Settings : AppRoute()
    data object About : AppRoute()
    data class Editor(val note: NoteDetail, val isExisting: Boolean) : AppRoute()
}

@Composable
fun NotesAppRoot(
    container: AppContainer,
    pendingOpenNoteId: String?,
    onPendingNoteHandled: () -> Unit,
    onSetAuthenticating: (Boolean) -> Unit,
    onSuppressNextLock: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val homeGridState = rememberLazyStaggeredGridState()

    val settings by container.preferences.settings.collectAsState()
    val dataVersion by container.repository.dataVersion.collectAsState()

    var route by remember { mutableStateOf<AppRoute>(AppRoute.Home) }
    var searchQuery by remember { mutableStateOf("") }
    var daysOnlyFilter by remember { mutableStateOf(false) }

    var homeNotes by remember { mutableStateOf<List<NoteSummary>>(emptyList()) }
    var trashNotes by remember { mutableStateOf<List<NoteSummary>>(emptyList()) }
    var homeSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trashSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingScrollNoteId by remember { mutableStateOf<String?>(null) }

    var startupUpdateRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    val backProgress = remember { Animatable(0f) }
    var editorBackProgress by remember { mutableFloatStateOf(0f) }
    val activeBackProgress = if (route is AppRoute.Editor) editorBackProgress else backProgress.value
    val parentRoute: AppRoute? = when (route) {
        AppRoute.About -> AppRoute.Settings
        AppRoute.Trash, AppRoute.Settings, is AppRoute.Editor -> AppRoute.Home
        AppRoute.Home -> null
    }
    fun syncReminders() {
        scope.launch {
            val targets = container.repository.getAllActiveDaysReminders()
            container.reminderScheduler.syncAll(targets)
        }
    }

    LaunchedEffect(dataVersion, searchQuery, daysOnlyFilter) {
        homeNotes = container.repository.getActiveNotes(query = searchQuery, daysOnly = daysOnlyFilter)
        val validIds = homeNotes.map { it.id }.toSet()
        homeSelectedIds = homeSelectedIds.intersect(validIds)
    }

    LaunchedEffect(route, homeNotes, pendingScrollNoteId, settings.viewMode) {
        val targetId = pendingScrollNoteId ?: return@LaunchedEffect
        if (route !is AppRoute.Home) return@LaunchedEffect
        val pinned = homeNotes.filter { it.isPinned }
        val others = homeNotes.filterNot { it.isPinned }
        val targetIndex = buildList<String?> {
            if (pinned.isNotEmpty()) {
                add(null)
                pinned.forEach { add(it.id) }
            }
            if (others.isNotEmpty()) {
                if (pinned.isNotEmpty()) add(null)
                others.forEach { add(it.id) }
            }
        }.indexOf(targetId)
        if (targetIndex >= 0) {
            if (settings.viewMode == ViewMode.LIST) {
                homeListState.animateScrollToItem(targetIndex)
            } else {
                homeGridState.animateScrollToItem(targetIndex)
            }
            pendingScrollNoteId = null
        } else if (container.repository.getNoteDetail(targetId) == null) {
            pendingScrollNoteId = null
        }
    }

    LaunchedEffect(dataVersion) {
        trashNotes = container.repository.getTrashNotes()
        val validIds = trashNotes.map { it.id }.toSet()
        trashSelectedIds = trashSelectedIds.intersect(validIds)
    }

    LaunchedEffect(pendingOpenNoteId) {
        val targetId = pendingOpenNoteId ?: return@LaunchedEffect
        val detail = container.repository.getNoteDetail(targetId)
        if (detail != null && detail.deletedAt == null) {
            route = AppRoute.Editor(detail, isExisting = true)
        }
        onPendingNoteHandled()
    }

    LaunchedEffect(Unit) {
        syncReminders()
        if (settings.autoCheckUpdates) {
            val currentVersion = AppInfo.versionName(context)
            UpdateChecker.checkLatest(currentVersion).onSuccess { release ->
                if (release.isNewer) {
                    startupUpdateRelease = release
                }
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    val canPopSubRoute = route !is AppRoute.Home &&
        route !is AppRoute.Editor &&
        !(route is AppRoute.Trash && trashSelectedIds.isNotEmpty())

    PredictiveBackHandler(enabled = canPopSubRoute && !drawerState.isOpen) { progressFlow ->
        try {
            progressFlow.collect { event ->
                backProgress.snapTo(event.progress)
            }
            route = if (route is AppRoute.About) AppRoute.Settings else AppRoute.Home
            backProgress.snapTo(0f)
        } catch (_: CancellationException) {
            backProgress.animateTo(0f, spring(stiffness = 400f))
        }
    }

    fun openNewNote(type: NoteType) {
        val draft = when (type) {
            NoteType.NOTE -> NoteDetail(type = NoteType.NOTE)
            NoteType.TODO -> NoteDetail(
                type = NoteType.TODO,
                todoItems = listOf(TodoItem(text = "", position = 0))
            )
            NoteType.DAYS -> NoteDetail(
                type = NoteType.DAYS,
                daysEntries = listOf(DaysEntry(targetEpochDay = DateUtils.todayEpochDay(), position = 0))
            )
        }
        route = AppRoute.Editor(draft, isExisting = false)
    }

    fun openExistingNote(noteId: String) {
        scope.launch {
            val detail = container.repository.getNoteDetail(noteId) ?: return@launch
            route = AppRoute.Editor(detail, isExisting = true)
        }
    }

    fun copyNotesToClipboard(ids: Set<String>) {
        if (ids.isEmpty()) return
        scope.launch {
            val text = container.repository.formatNotesForClipboard(ids)
            if (text.isNotBlank()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(resources.getString(R.string.app_name), text))
                homeSelectedIds = emptySet()
                snackbarHostState.showSnackbar(resources.getString(R.string.copied_to_clipboard))
            } else {
                homeSelectedIds = emptySet()
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = route is AppRoute.Home && homeSelectedIds.isEmpty(),
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(
                    icon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_notes)) },
                    selected = route is AppRoute.Home,
                    onClick = {
                        scope.launch { drawerState.close() }
                        route = AppRoute.Home
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                val deleteIcon = if (trashNotes.isEmpty()) Icons.Outlined.DeleteOutline else Icons.Default.Delete
                NavigationDrawerItem(
                    icon = { Icon(deleteIcon, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_trash)) },
                    selected = route is AppRoute.Trash,
                    onClick = {
                        scope.launch { drawerState.close() }
                        trashSelectedIds = emptySet()
                        route = AppRoute.Trash
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) },
                    selected = route is AppRoute.Settings || route is AppRoute.About,
                    onClick = {
                        scope.launch { drawerState.close() }
                        route = AppRoute.Settings
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            snackbarHost = { SwipeableSnackbarHost(snackbarHostState) }
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (activeBackProgress > 0f && parentRoute != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = activeBackProgress.coerceIn(0f, 1f)
                                val scale = 0.96f + p * 0.04f
                                scaleX = scale
                                scaleY = scale
                                alpha = 0.6f + p * 0.4f
                            }
                    ) {
                        when (parentRoute) {
                            AppRoute.Home -> HomeScreen(
                                notes = homeNotes,
                                searchQuery = searchQuery,
                                daysOnlyFilter = daysOnlyFilter,
                                viewMode = settings.viewMode,
                                homeFontSizeSp = settings.homeFontSizeSp,
                                previewMaxLines = settings.previewMaxLines,
                                listState = homeListState,
                                gridState = homeGridState,
                                selectedIds = emptySet(),
                                onSearchQueryChange = {},
                                onToggleDaysOnlyFilter = {},
                                onOpenDrawer = {},
                                onNoteClick = {},
                                onCreateNote = {},
                                onSelectionChange = {},
                                onCopySelected = {},
                                onTogglePinSelected = {},
                                onTrashSelected = {},
                                onDeleteSelectedForever = {},
                                resolveAttachmentFile = container.attachmentStore::fileFor
                            )

                            AppRoute.Settings -> SettingsScreen(
                                settings = settings,
                                preferences = container.preferences,
                                backupManager = container.backupManager,
                                externalImportManager = container.externalImportManager,
                                attachmentStore = container.attachmentStore,
                                onSetAuthenticating = {},
                                onSuppressNextLock = {},
                                onDataRestored = {},
                                onOpenAbout = {},
                                onBack = {}
                            )

                            else -> Unit
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = activeBackProgress
                            if (p > 0f) {
                                val scale = 1f - p * 0.06f
                                scaleX = scale
                                scaleY = scale
                                translationX = p * 48f
                                shape = RoundedCornerShape(28.dp * p)
                                clip = true
                            }
                        }
                        .background(MaterialTheme.colorScheme.background)
                ) {
                when (val current = route) {
                    AppRoute.Home -> HomeScreen(
                        notes = homeNotes,
                        searchQuery = searchQuery,
                        daysOnlyFilter = daysOnlyFilter,
                        viewMode = settings.viewMode,
                        homeFontSizeSp = settings.homeFontSizeSp,
                        previewMaxLines = settings.previewMaxLines,
                        listState = homeListState,
                        gridState = homeGridState,
                        selectedIds = homeSelectedIds,
                        onSearchQueryChange = { searchQuery = it },
                        onToggleDaysOnlyFilter = { daysOnlyFilter = !daysOnlyFilter },
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onNoteClick = ::openExistingNote,
                        onCreateNote = ::openNewNote,
                        onSelectionChange = { homeSelectedIds = it },
                        onCopySelected = { copyNotesToClipboard(homeSelectedIds) },
                        onTogglePinSelected = { pin ->
                            val ids = homeSelectedIds
                            scope.launch {
                                container.repository.setPinned(ids, pin)
                                homeSelectedIds = emptySet()
                            }
                        },
                        onTrashSelected = {
                            val ids = homeSelectedIds
                            scope.launch {
                                container.repository.moveToTrash(ids)
                                homeSelectedIds = emptySet()
                                syncReminders()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.moved_to_trash_count, ids.size)
                                )
                            }
                        },
                        onDeleteSelectedForever = {
                            val ids = homeSelectedIds
                            scope.launch {
                                val count = container.repository.deletePermanently(ids)
                                homeSelectedIds = emptySet()
                                syncReminders()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.deleted_count, count)
                                )
                            }
                        },
                        resolveAttachmentFile = container.attachmentStore::fileFor
                    )

                    AppRoute.Trash -> TrashScreen(
                        notes = trashNotes,
                        viewMode = settings.viewMode,
                        homeFontSizeSp = settings.homeFontSizeSp,
                        previewMaxLines = settings.previewMaxLines,
                        selectedIds = trashSelectedIds,
                        onSelectionChange = { trashSelectedIds = it },
                        onRestoreSelected = {
                            val ids = trashSelectedIds
                            scope.launch {
                                container.repository.restoreFromTrash(ids)
                                trashSelectedIds = emptySet()
                                syncReminders()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.restored_count, ids.size)
                                )
                            }
                        },
                        onDeleteSelectedForever = {
                            val ids = trashSelectedIds
                            scope.launch {
                                val count = container.repository.deletePermanently(ids)
                                trashSelectedIds = emptySet()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.deleted_count, count)
                                )
                            }
                        },
                        onEmptyTrash = {
                            scope.launch {
                                val count = container.repository.emptyTrash()
                                trashSelectedIds = emptySet()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.deleted_count, count)
                                )
                            }
                        },
                        onBack = { route = AppRoute.Home },
                        resolveAttachmentFile = container.attachmentStore::fileFor
                    )

                    AppRoute.Settings -> SettingsScreen(
                        settings = settings,
                        preferences = container.preferences,
                        backupManager = container.backupManager,
                        externalImportManager = container.externalImportManager,
                        attachmentStore = container.attachmentStore,
                        onSetAuthenticating = onSetAuthenticating,
                        onSuppressNextLock = onSuppressNextLock,
                        onDataRestored = { syncReminders() },
                        onOpenAbout = { route = AppRoute.About },
                        onBack = { route = AppRoute.Home }
                    )

                    AppRoute.About -> AboutScreen(
                        onSuppressNextLock = onSuppressNextLock,
                        onBack = { route = AppRoute.Settings }
                    )

                    is AppRoute.Editor -> EditorScreen(
                        initialNote = current.note,
                        isExistingNote = current.isExisting,
                        editorFontSizeSp = settings.editorFontSizeSp,
                        repository = container.repository,
                        attachmentStore = container.attachmentStore,
                        audioPlayback = container.audioPlayback,
                        onSuppressNextLock = onSuppressNextLock,
                        onRemindersChanged = ::syncReminders,
                        onBack = {
                            if (!current.isExisting) {
                                pendingScrollNoteId = current.note.id
                            }
                            route = AppRoute.Home
                        },
                        onMovedToTrash = {
                            route = AppRoute.Home
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.editor_note_moved_to_trash)
                                )
                            }
                        },
                        onDeletedForever = {
                            route = AppRoute.Home
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.deleted_count, 1)
                                )
                            }
                        },
                        onBackProgressChange = { editorBackProgress = it }
                    )
                }
                }
            }
        }
    }

    startupUpdateRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { startupUpdateRelease = null },
            title = { Text(stringResource(R.string.settings_update_available_title, release.tagName)) },
            text = {
                Text(
                    text = release.body.ifBlank { release.title }.take(600),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        startupUpdateRelease = null
                        onSuppressNextLock()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_update_available_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { startupUpdateRelease = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
