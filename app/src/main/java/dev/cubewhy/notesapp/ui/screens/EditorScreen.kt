package dev.cubewhy.notesapp.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import coil.compose.AsyncImage
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.AttachmentKind
import dev.cubewhy.notesapp.data.AttachmentStore
import dev.cubewhy.notesapp.data.DaysEntry
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteDetail
import dev.cubewhy.notesapp.data.NotesRepository
import dev.cubewhy.notesapp.data.TodoItem
import dev.cubewhy.notesapp.media.AudioPlaybackController
import dev.cubewhy.notesapp.ui.components.AudioPlayerCard
import dev.cubewhy.notesapp.ui.components.ConfirmActionDialog
import dev.cubewhy.notesapp.ui.components.EditableDaysCard
import dev.cubewhy.notesapp.ui.components.SwipeableSnackbarHost
import dev.cubewhy.notesapp.ui.components.VoiceRecorderDialog
import dev.cubewhy.notesapp.ui.components.ZoomableImageViewer
import dev.cubewhy.notesapp.ui.editor.EditorBlockKeys
import dev.cubewhy.notesapp.ui.editor.NoteEditorHistory
import dev.cubewhy.notesapp.widget.NoteWidgetProvider
import dev.cubewhy.notesapp.ui.theme.AmberPin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextOverflow
import dev.cubewhy.notesapp.data.NoteReference
import dev.cubewhy.notesapp.data.NoteSummary
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.cubewhy.notesapp.ui.components.NotePickerScreen
import dev.cubewhy.notesapp.data.NoteExportPalette
import dev.cubewhy.notesapp.data.NoteImageExporter
import dev.cubewhy.notesapp.core.AppPreferences
import dev.cubewhy.notesapp.data.DaysMode
import dev.cubewhy.notesapp.ui.editor.EditorCursorRestoration
import dev.cubewhy.notesapp.ui.editor.EditorFieldKeys
import dev.cubewhy.notesapp.ui.editor.EditorSelection

private val editorPersistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private data class EditorMatch(
    val fieldKey: String,
    val start: Int,
    val end: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    initialNote: NoteDetail,
    isExistingNote: Boolean,
    editorFontSizeSp: Int,
    homeFontSizeSp: Int = editorFontSizeSp,
    previewMaxLines: Int = 4,
    fullscreenDaysMaxHeightPx: Int = AppPreferences.DEFAULT_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
    exportWatermark: String = AppPreferences.DEFAULT_EXPORT_WATERMARK,
    repository: NotesRepository,
    attachmentStore: AttachmentStore,
    audioPlayback: AudioPlaybackController,
    onSuppressNextLock: () -> Unit,
    onRemindersChanged: () -> Unit,
    onBack: () -> Unit,
    onMovedToTrash: () -> Unit,
    onDeletedForever: () -> Unit,
    onDiscarded: () -> Unit = onBack,
    onOpenNote: (String) -> Unit = {},
    onBackProgressChange: (Float) -> Unit = {},
    isPreview: Boolean = false
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    val bodyFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }

    val history = remember(initialNote.id) { NoteEditorHistory(initialNote) }
    val uiState by history.state.collectAsState()
    val note = uiState.note
    var bodyFieldValue by remember(initialNote.id) {
        mutableStateOf(
            TextFieldValue(
                text = note.body,
                selection = TextRange(note.body.length)
            )
        )
    }
    var lastAppliedBodyRevision by remember(initialNote.id) { mutableLongStateOf(0L) }
    LaunchedEffect(note.body, uiState.cursorRestoration) {
        val restoration = uiState.cursorRestoration
        if (restoration != null &&
            restoration.revision != lastAppliedBodyRevision &&
            restoration.cursor.fieldKey == EditorFieldKeys.BODY
        ) {
            lastAppliedBodyRevision = restoration.revision
            bodyFieldValue = TextFieldValue(
                text = note.body,
                selection = restoration.cursor.selection.toTextRange(note.body.length),
                composition = null
            )
            runCatching { bodyFocusRequester.requestFocus() }
        } else if (bodyFieldValue.text != note.body) {
            val clamped = bodyFieldValue.selection.end.coerceIn(0, note.body.length)
            bodyFieldValue = TextFieldValue(
                text = note.body,
                selection = TextRange(clamped),
                composition = null
            )
        }
    }

    val playbackState by audioPlayback.state.collectAsState()

    var showInsertSheet by remember { mutableStateOf(false) }
    var showRefPickerSheet by remember { mutableStateOf(false) }
    var refSearchQuery by remember { mutableStateOf("") }
    var refDaysOnly by remember { mutableStateOf(false) }
    var refCandidates by remember { mutableStateOf<List<NoteSummary>>(emptyList()) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showRecorderDialog by remember { mutableStateOf(false) }
    var showDeleteForeverDialog by remember { mutableStateOf(false) }
    var viewingImage by remember { mutableStateOf<NoteAttachment?>(null) }
    var isExiting by remember(initialNote.id) { mutableStateOf(false) }
    var movedToTrash by remember { mutableStateOf(false) }

    var searchActive by remember { mutableStateOf(false) }
    var inNoteQuery by remember { mutableStateOf("") }
    var activeMatchIndex by remember { mutableIntStateOf(0) }
    var scrollContentCoords by remember {
        mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(
            null
        )
    }
    val matchTargetCoords =
        remember { mutableStateMapOf<String, androidx.compose.ui.layout.LayoutCoordinates>() }
    val fieldTextLayouts =
        remember { mutableStateMapOf<String, androidx.compose.ui.text.TextLayoutResult>() }

    val backProgress = remember { Animatable(0f) }
    if (!isPreview) {
        LaunchedEffect(backProgress) {
            snapshotFlow { backProgress.value }.collect { onBackProgressChange(it) }
        }
        DisposableEffect(Unit) {
            onDispose { onBackProgressChange(0f) }
        }
    }

    val orderedBlockKeys = remember(note.daysEntries, note.todoItems, note.blockOrder) {
        EditorBlockKeys.resolveOrder(note)
    }

    val searchMatches = remember(note, orderedBlockKeys, inNoteQuery, searchActive) {
        if (!searchActive || inNoteQuery.isBlank()) {
            emptyList()
        } else {
            collectMatches(note, orderedBlockKeys, inNoteQuery)
        }
    }

    LaunchedEffect(searchMatches.size) {
        activeMatchIndex = if (searchMatches.isEmpty()) 0 else activeMatchIndex.coerceIn(
            0,
            searchMatches.lastIndex
        )
    }

    val scrollDensity = LocalDensity.current
    LaunchedEffect(searchActive, inNoteQuery, activeMatchIndex, searchMatches) {
        if (!searchActive || inNoteQuery.isBlank()) return@LaunchedEffect
        val match = searchMatches.getOrNull(activeMatchIndex) ?: return@LaunchedEffect
        val rootCoords = scrollContentCoords ?: return@LaunchedEffect
        val coordKey = when {
            match.fieldKey.startsWith(EditorFieldKeys.TODO_PREFIX) -> EditorBlockKeys.TODO_LIST
            match.fieldKey.startsWith(EditorFieldKeys.DAYS_PREFIX) -> EditorBlockKeys.daysKey(
                match.fieldKey.removePrefix(EditorFieldKeys.DAYS_PREFIX)
            )

            else -> match.fieldKey
        }
        val targetCoords = matchTargetCoords[coordKey] ?: return@LaunchedEffect
        if (!rootCoords.isAttached || !targetCoords.isAttached) return@LaunchedEffect
        val topInContent = rootCoords.localPositionOf(
            targetCoords,
            androidx.compose.ui.geometry.Offset.Zero
        ).y
        val lineOffsetY = fieldTextLayouts[match.fieldKey]?.let { layout ->
            val maxIndex = (layout.layoutInput.text.length - 1).coerceAtLeast(0)
            val safeOffset = match.start.coerceIn(0, maxIndex)
            layout.getBoundingBox(safeOffset).top
        } ?: 0f
        val marginPx = with(scrollDensity) { 72.dp.toPx() }
        val targetScroll = (topInContent + lineOffsetY - marginPx)
            .toInt()
            .coerceIn(0, scrollState.maxValue)
        scrollState.animateScrollTo(targetScroll)
    }

    LaunchedEffect(searchActive) {
        if (searchActive) {
            delay(80L.milliseconds)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    // Keep hashes referenced by this editor session (including undo stack) safe from GC.
    LaunchedEffect(uiState.note.attachments) {
        attachmentStore.protectHashes(history.trackedAttachmentHashes())
    }

    // Safety-net persistence if EditorScreen leaves composition unexpectedly (e.g. external navigation).
    DisposableEffect(Unit) {
        onDispose {
            val tracked = history.trackedAttachmentHashes()
            attachmentStore.clearProtectedHashes(tracked)
            if (!isExiting && !movedToTrash) {
                val snapshot = history.currentNote
                val dirty = history.isDirty
                editorPersistenceScope.launch {
                    if (snapshot.isMeaningfullyEmpty() && !isExistingNote) {
                        attachmentStore.collectGarbage()
                    } else if (dirty) {
                        repository.saveNote(snapshot, runGc = true)
                    }
                }
            }
        }
    }

    // Auto-save debounced changes for non-empty notes.
    LaunchedEffect(note, uiState.isDirty) {
        if (!uiState.isDirty) return@LaunchedEffect
        delay(500L.milliseconds)
        if (isExiting || movedToTrash) return@LaunchedEffect
        if (!note.isMeaningfullyEmpty() || isExistingNote) {
            val savedAt = repository.saveNote(note, runGc = false, touchUpdatedAt = true)
            history.markSaved(savedAt)
            onRemindersChanged()
        }
    }

    LaunchedEffect(playbackState.error) {
        val err = playbackState.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        audioPlayback.clearError()
    }

    val insetsView = LocalView.current
    val insetsDensity = LocalDensity.current
    val exitFocusManager = LocalFocusManager.current
    val exitKeyboardController = LocalSoftwareKeyboardController.current
    var bottomInsetPx by remember { mutableIntStateOf(0) }

    DisposableEffect(insetsView) {
        val listener = OnApplyWindowInsetsListener { v, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            val imeBottom = if (imeVisible) {
                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            } else {
                0
            }
            bottomInsetPx = maxOf(navBottom, imeBottom)
            ViewCompat.onApplyWindowInsets(v, insets)
        }
        ViewCompat.setOnApplyWindowInsetsListener(insetsView, listener)
        ViewCompat.requestApplyInsets(insetsView)
        onDispose {
            ViewCompat.setOnApplyWindowInsetsListener(insetsView, null)
        }
    }

    val bottomInsetDp = with(insetsDensity) { bottomInsetPx.toDp() }
    fun persistAndExit() {
        if (isExiting) return
        isExiting = true
        exitKeyboardController?.hide()
        exitFocusManager.clearFocus(force = true)
        scope.launch {
            val current = history.currentNote
            val dirty = history.isDirty
            attachmentStore.clearProtectedHashes(history.trackedAttachmentHashes())
            if (current.isMeaningfullyEmpty()) {
                if (isExistingNote) {
                    repository.deletePermanently(listOf(current.id))
                    onRemindersChanged()
                }
                attachmentStore.collectGarbage()
            } else if (dirty) {
                val savedAt = repository.saveNote(current, runGc = true, touchUpdatedAt = true)
                history.markSaved(savedAt)
                onRemindersChanged()
            } else {
                // Note was not modified since opening/last save: preserve updatedAt untouched.
                attachmentStore.collectGarbage()
            }
            onBack()
        }
    }

    fun openReferencedNote(ref: NoteReference) {
        if (isExiting) return
        if (ref.isTargetMissing) {
            scope.launch {
                snackbarHostState.showSnackbar(resources.getString(R.string.editor_ref_missing))
            }
            return
        }
        isExiting = true
        exitKeyboardController?.hide()
        exitFocusManager.clearFocus(force = true)
        scope.launch {
            val current = history.currentNote
            val dirty = history.isDirty
            attachmentStore.clearProtectedHashes(history.trackedAttachmentHashes())
            if (current.isMeaningfullyEmpty()) {
                if (isExistingNote) {
                    repository.deletePermanently(listOf(current.id))
                    onRemindersChanged()
                }
                attachmentStore.collectGarbage()
            } else if (dirty) {
                val savedAt = repository.saveNote(current, runGc = true, touchUpdatedAt = true)
                history.markSaved(savedAt)
                onRemindersChanged()
            } else {
                attachmentStore.collectGarbage()
            }
            onOpenNote(ref.targetNoteId)
        }
    }

    LaunchedEffect(showRefPickerSheet, refSearchQuery, refDaysOnly, note.references) {
        if (!showRefPickerSheet) return@LaunchedEffect
        val existingIds = note.references.map { it.targetNoteId }.toSet()
        refCandidates = repository.getActiveNotes(query = refSearchQuery, daysOnly = refDaysOnly)
            .filter { it.id != note.id && it.id !in existingIds }
    }

    // Predictive back gesture: close search bar first if open; otherwise save and navigate back smoothly.
    PredictiveBackHandler(
        enabled = !isPreview && viewingImage == null && !showInsertSheet && !showRefPickerSheet && !showMenuSheet && !showRecorderDialog && !showDeleteForeverDialog
    ) { progressFlow ->
        if (searchActive) {
            try {
                progressFlow.collect { /* no-op */ }
                searchActive = false
                inNoteQuery = ""
            } catch (_: CancellationException) {
                // Keep search bar open on canceled back gesture.
            }
            return@PredictiveBackHandler
        }
        try {
            progressFlow.collect { event ->
                backProgress.snapTo(event.progress)
            }
            persistAndExit()
        } catch (_: CancellationException) {
            backProgress.animateTo(0f, spring(stiffness = 400f))
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            attachmentStore.importFromUri(uri, AttachmentKind.IMAGE)
                .onSuccess { attachment -> history.addAttachment(attachment) }
                .onFailure {
                    snackbarHostState.showSnackbar(resources.getString(R.string.editor_import_failed))
                }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            attachmentStore.importFromUri(uri, AttachmentKind.AUDIO)
                .onSuccess { attachment -> history.addAttachment(attachment) }
                .onFailure {
                    snackbarHostState.showSnackbar(resources.getString(R.string.editor_import_failed))
                }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showRecorderDialog = true
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(resources.getString(R.string.editor_mic_permission_denied))
            }
        }
    }

    val exportColorScheme = MaterialTheme.colorScheme
    val exportImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val current = history.currentNote
        val palette = NoteExportPalette.fromColorScheme(exportColorScheme)
        scope.launch {
            NoteImageExporter.exportToUri(
                context = context,
                targetUri = uri,
                note = current,
                attachmentStore = attachmentStore,
                palette = palette,
                editorFontSizeSp = editorFontSizeSp,
                fullscreenDaysMaxHeightPx = fullscreenDaysMaxHeightPx,
                watermarkText = exportWatermark
            ).onSuccess {
                snackbarHostState.showSnackbar(resources.getString(R.string.editor_export_image_success))
            }.onFailure {
                snackbarHostState.showSnackbar(resources.getString(R.string.editor_export_image_failed))
            }
        }
    }

    val shareImageTitle = stringResource(R.string.editor_share_image_title)

    fun shareNoteImage() {
        val current = history.currentNote
        val palette = NoteExportPalette.fromColorScheme(exportColorScheme)

        scope.launch {
            val shareDir = File(context.cacheDir, "shares").apply { mkdirs() }
            val imageFile = File(shareDir, "note_${System.currentTimeMillis()}.png")

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )

            NoteImageExporter.exportToUri(
                context = context,
                targetUri = contentUri,
                note = current,
                attachmentStore = attachmentStore,
                palette = palette,
                editorFontSizeSp = editorFontSizeSp,
                fullscreenDaysMaxHeightPx = fullscreenDaysMaxHeightPx,
                watermarkText = exportWatermark
            ).onSuccess {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    clipData = ClipData.newUri(
                        context.contentResolver,
                        shareImageTitle,
                        contentUri
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, shareImageTitle).apply {
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(chooser)
            }.onFailure {
                snackbarHostState.showSnackbar(resources.getString(R.string.editor_export_image_failed))
            }
        }
    }

    fun launchRecordAudio() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showRecorderDialog = true
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun shareCurrentNote() {
        val current = history.currentNote
        val text = repository.formatNoteAsPlainText(current)
        val files = current.attachments
            .map { attachmentStore.fileFor(it) to it.mimeType }
            .filter { [file, _] -> file.exists() }

        onSuppressNextLock()
        val intent = if (files.size == 1) {
            val [file, mime] = files.first()
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text.ifBlank { current.title })
            }
        }
        val chooser =
            Intent.createChooser(intent, resources.getString(R.string.editor_share_chooser))
        runCatching { context.startActivity(chooser) }
    }

    fun ensureNotificationPermissionIfNeeded(entry: DaysEntry) {
        if (!entry.notifyEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val matchBgColor = MaterialTheme.colorScheme.tertiaryContainer
    val matchFgColor = MaterialTheme.colorScheme.onTertiaryContainer
    val activeMatchBgColor = MaterialTheme.colorScheme.primary
    val activeMatchFgColor = MaterialTheme.colorScheme.onPrimary
    val activeMatch = searchMatches.getOrNull(activeMatchIndex)

    fun highlightTransformation(fieldKey: String): VisualTransformation {
        if (!searchActive || inNoteQuery.isBlank()) return VisualTransformation.None
        return HighlightSearchTransformation(
            query = inNoteQuery,
            activeRange = if (activeMatch?.fieldKey == fieldKey) activeMatch.start until activeMatch.end else null,
            matchBg = matchBgColor,
            matchFg = matchFgColor,
            activeBg = activeMatchBgColor,
            activeFg = activeMatchFgColor
        )
    }

    val imageAttachments = remember(note.attachments) {
        note.attachments.filter { it.kind == AttachmentKind.IMAGE }
    }
    val audioAttachments = remember(note.attachments) {
        note.attachments.filter { it.kind == AttachmentKind.AUDIO }
    }
    val daysByKey = remember(note.daysEntries) {
        note.daysEntries.associateBy { EditorBlockKeys.daysKey(it.id) }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { persistAndExit() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back)
                                )
                            }
                        },
                        title = {},
                        actions = {
                            if (note.isPinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = stringResource(R.string.section_pinned),
                                    tint = AmberPin,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    searchActive = !searchActive
                                    if (!searchActive) {
                                        inNoteQuery = ""
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.editor_search_action)
                                )
                            }
                        }
                    )

                    AnimatedVisibility(
                        visible = searchActive,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        EditorSearchBar(
                            query = inNoteQuery,
                            matchCount = searchMatches.size,
                            activeIndex = activeMatchIndex,
                            focusRequester = searchFocusRequester,
                            onQueryChange = {
                                inNoteQuery = it
                                activeMatchIndex = 0
                            },
                            onPrevious = {
                                if (searchMatches.isNotEmpty()) {
                                    activeMatchIndex =
                                        (activeMatchIndex - 1 + searchMatches.size) % searchMatches.size
                                }
                            },
                            onNext = {
                                if (searchMatches.isNotEmpty()) {
                                    activeMatchIndex = (activeMatchIndex + 1) % searchMatches.size
                                }
                            },
                            onClose = {
                                searchActive = false
                                inNoteQuery = ""
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(bottom = bottomInsetDp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val viewportMinHeight = maxHeight
                        val enterBodyInputMode: () -> Unit = {
                            bodyFieldValue = bodyFieldValue.copy(
                                selection = TextRange(bodyFieldValue.text.length),
                                composition = null
                            )
                            runCatching { bodyFocusRequester.requestFocus() }
                            exitKeyboardController?.show()
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .heightIn(min = viewportMinHeight)
                                .onGloballyPositioned {
                                    scrollContentCoords = it
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = enterBodyInputMode
                                )
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PlainField(
                                    value = note.title,
                                    onValueChange = { text, selectionBefore, selectionAfter ->
                                        history.updateTitle(text, selectionBefore, selectionAfter)
                                    },
                                    placeholder = stringResource(R.string.editor_title_hint),
                                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    visualTransformation = highlightTransformation(EditorFieldKeys.TITLE),
                                    singleLine = false,
                                    fieldKey = EditorFieldKeys.TITLE,
                                    cursorRestoration = uiState.cursorRestoration,
                                    onTextLayout = { fieldTextLayouts[EditorFieldKeys.TITLE] = it },
                                    modifier = Modifier.onGloballyPositioned {
                                        matchTargetCoords[EditorFieldKeys.TITLE] = it
                                    }
                                )
                                Text(
                                    text = stringResource(
                                        R.string.editor_saved_at,
                                        DateUtils.formatDateTime(note.updatedAt)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(
                                        R.string.editor_created_at,
                                        DateUtils.formatDateTime(note.createdAt)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val canReorderBlocks = orderedBlockKeys.size > 1
                            val blockHaptics = LocalHapticFeedback.current
                            val blockView = LocalView.current
                            val blockHeights = remember { mutableStateMapOf<String, Int>() }
                            val latestBlockKeys by rememberUpdatedState(orderedBlockKeys)
                            val blockScope = rememberCoroutineScope()
                            var draggingBlockKey by remember { mutableStateOf<String?>(null) }
                            var settlingBlockKey by remember { mutableStateOf<String?>(null) }
                            var blockDragOffsetY by remember { mutableFloatStateOf(0f) }
                            val blockSettleOffset = remember { Animatable(0f) }

                            fun finishBlockDrag() {
                                val activeKey = draggingBlockKey ?: return
                                val startOffset = blockDragOffsetY
                                settlingBlockKey = activeKey
                                draggingBlockKey = null
                                blockDragOffsetY = 0f
                                blockScope.launch {
                                    blockSettleOffset.snapTo(startOffset)
                                    blockSettleOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.82f,
                                            stiffness = 450f
                                        )
                                    )
                                    if (settlingBlockKey == activeKey) {
                                        settlingBlockKey = null
                                    }
                                }
                            }

                            orderedBlockKeys.forEach { blockKey ->
                                key(blockKey) {
                                    val isDraggingBlock = draggingBlockKey == blockKey
                                    val isSettlingBlock = settlingBlockKey == blockKey
                                    val blockScale by animateFloatAsState(
                                        targetValue = if (isDraggingBlock) 1.02f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.85f,
                                            stiffness = 500f
                                        ),
                                        label = "blockDragScale"
                                    )
                                    val blockElevation by animateFloatAsState(
                                        targetValue = if (isDraggingBlock) 8f else 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.85f,
                                            stiffness = 500f
                                        ),
                                        label = "blockDragElevation"
                                    )
                                    val dragHandleMod = if (canReorderBlocks) {
                                        Modifier
                                            .size(30.dp)
                                            .pointerInput(blockKey) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        settlingBlockKey = null
                                                        draggingBlockKey = blockKey
                                                        blockDragOffsetY = 0f
                                                        blockHaptics.performHapticFeedback(
                                                            HapticFeedbackType.LongPress
                                                        )
                                                    },
                                                    onDragEnd = { finishBlockDrag() },
                                                    onDragCancel = { finishBlockDrag() },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        blockDragOffsetY += dragAmount
                                                        val currentKeys = latestBlockKeys
                                                        val currentIndex =
                                                            currentKeys.indexOf(blockKey)
                                                        if (currentIndex < 0) return@detectVerticalDragGestures

                                                        val tickConstant =
                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                            } else {
                                                                HapticFeedbackConstants.CLOCK_TICK
                                                            }

                                                        if (dragAmount > 0f && currentIndex < currentKeys.lastIndex) {
                                                            val nextKey =
                                                                currentKeys[currentIndex + 1]
                                                            val nextHeight =
                                                                (blockHeights[nextKey]
                                                                    ?: 0).toFloat()
                                                            if (nextHeight > 0f && blockDragOffsetY > nextHeight * 0.55f) {
                                                                history.moveBlock(
                                                                    currentIndex,
                                                                    currentIndex + 1
                                                                )
                                                                blockDragOffsetY -= nextHeight
                                                                blockView.performHapticFeedback(
                                                                    tickConstant
                                                                )
                                                            }
                                                        } else if (dragAmount < 0f && currentIndex > 0) {
                                                            val prevKey =
                                                                currentKeys[currentIndex - 1]
                                                            val prevHeight =
                                                                (blockHeights[prevKey]
                                                                    ?: 0).toFloat()
                                                            if (prevHeight > 0f && blockDragOffsetY < -prevHeight * 0.55f) {
                                                                history.moveBlock(
                                                                    currentIndex,
                                                                    currentIndex - 1
                                                                )
                                                                blockDragOffsetY += prevHeight
                                                                blockView.performHapticFeedback(
                                                                    tickConstant
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                            .padding(5.dp)
                                    } else {
                                        null
                                    }

                                    val blockWrapperModifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDraggingBlock || isSettlingBlock) 1f else 0f)
                                        .onSizeChanged { size ->
                                            blockHeights[blockKey] = size.height
                                        }
                                        .graphicsLayer {
                                            translationY = when {
                                                isDraggingBlock -> blockDragOffsetY
                                                isSettlingBlock -> blockSettleOffset.value
                                                else -> 0f
                                            }
                                            scaleX = blockScale
                                            scaleY = blockScale
                                            shadowElevation = blockElevation
                                        }

                                    if (blockKey == EditorBlockKeys.TODO_LIST && note.todoItems.isNotEmpty()) {
                                        TodoSection(
                                            items = note.todoItems,
                                            showBlockReorderControls = canReorderBlocks,
                                            blockDragHandleModifier = dragHandleMod,
                                            isBlockDragging = isDraggingBlock,
                                            itemVisualTransformation = { itemId ->
                                                highlightTransformation(EditorFieldKeys.todoKey(itemId))
                                            },
                                            cursorRestoration = uiState.cursorRestoration,
                                            fontSizeSp = editorFontSizeSp,
                                            onToggle = { history.toggleTodoItem(it) },
                                            onTextChange = { id, text, selectionBefore, selectionAfter ->
                                                history.updateTodoText(id, text, selectionBefore, selectionAfter)
                                            },
                                            onMoveItem = { fromIdx, toIdx -> history.moveTodoItem(fromIdx, toIdx) },
                                            onRemove = { history.removeTodoItem(it) },
                                            onAddItem = { history.addTodoItem("") },
                                            modifier = blockWrapperModifier.onGloballyPositioned {
                                                matchTargetCoords[EditorBlockKeys.TODO_LIST] = it
                                            }
                                        )
                                    } else {
                                        val entry = daysByKey[blockKey]
                                        if (entry != null) {
                                            EditableDaysCard(
                                                entry = entry,
                                                dragHandleModifier = dragHandleMod,
                                                isDragging = isDraggingBlock,
                                                labelVisualTransformation = highlightTransformation(
                                                    EditorFieldKeys.daysKey(entry.id)
                                                ),
                                                cursorRestoration = uiState.cursorRestoration,
                                                onLabelChange = { label, selectionBefore, selectionAfter ->
                                                    history.updateDaysEntry(
                                                        entry = entry.copy(label = label, mode = DaysMode.AUTO),
                                                        selectionBefore = selectionBefore,
                                                        selectionAfter = selectionAfter
                                                    )
                                                },
                                                onChange = { updated ->
                                                    ensureNotificationPermissionIfNeeded(updated)
                                                    history.updateDaysEntry(updated)
                                                },
                                                onRemove = { history.removeDaysEntry(entry.id) },
                                                modifier = blockWrapperModifier.onGloballyPositioned {
                                                    matchTargetCoords[blockKey] = it
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (imageAttachments.isNotEmpty()) {
                                ImageAttachmentsGrid(
                                    images = imageAttachments,
                                    resolveFile = attachmentStore::fileFor,
                                    onOpenImage = { viewingImage = it },
                                    onRemoveImage = { history.removeAttachment(it.id) },
                                ) { fromId, toId -> history.moveAttachment(fromId, toId) }
                            }

                            if (audioAttachments.isNotEmpty()) {
                                val audioHaptics = LocalHapticFeedback.current
                                val audioView = LocalView.current
                                val audioItemHeights = remember { mutableStateMapOf<String, Int>() }
                                val latestAudioItems by rememberUpdatedState(audioAttachments)
                                var draggingAudioId by remember { mutableStateOf<String?>(null) }
                                var audioDragOffsetY by remember { mutableFloatStateOf(0f) }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    audioAttachments.forEach { attachment ->
                                        key(attachment.id) {
                                            val file = attachmentStore.fileFor(attachment)
                                            val isDraggingAudio = draggingAudioId == attachment.id
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .zIndex(if (isDraggingAudio) 1f else 0f)
                                                    .onSizeChanged { size ->
                                                        audioItemHeights[attachment.id] =
                                                            size.height
                                                    }
                                                    .graphicsLayer {
                                                        if (isDraggingAudio) {
                                                            translationY = audioDragOffsetY
                                                            scaleX = 1.02f
                                                            scaleY = 1.02f
                                                            shadowElevation = 8f
                                                        }
                                                    }
                                            ) {
                                                if (audioAttachments.size > 1) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DragIndicator,
                                                        contentDescription = stringResource(R.string.editor_move_up),
                                                        tint = if (isDraggingAudio) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .pointerInput(attachment.id) {
                                                                detectVerticalDragGestures(
                                                                    onDragStart = {
                                                                        draggingAudioId =
                                                                            attachment.id
                                                                        audioDragOffsetY = 0f
                                                                        audioHaptics.performHapticFeedback(
                                                                            HapticFeedbackType.LongPress
                                                                        )
                                                                    },
                                                                    onDragEnd = {
                                                                        draggingAudioId = null
                                                                        audioDragOffsetY = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        draggingAudioId = null
                                                                        audioDragOffsetY = 0f
                                                                    },
                                                                    onVerticalDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        audioDragOffsetY += dragAmount
                                                                        val currentList =
                                                                            latestAudioItems
                                                                        var currentIndex =
                                                                            currentList.indexOfFirst { it.id == attachment.id }
                                                                        if (currentIndex < 0) return@detectVerticalDragGestures

                                                                        val tickConstant =
                                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                                                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                                            } else {
                                                                                HapticFeedbackConstants.CLOCK_TICK
                                                                            }

                                                                        while (currentIndex < currentList.lastIndex) {
                                                                            val nextItem =
                                                                                currentList[currentIndex + 1]
                                                                            val nextHeight =
                                                                                (audioItemHeights[nextItem.id]
                                                                                    ?: 0).toFloat()
                                                                            if (nextHeight <= 0f || audioDragOffsetY <= nextHeight / 2f) break
                                                                            history.moveAttachment(
                                                                                attachment.id,
                                                                                nextItem.id
                                                                            )
                                                                            audioDragOffsetY -= nextHeight
                                                                            currentIndex++
                                                                            audioView.performHapticFeedback(
                                                                                tickConstant
                                                                            )
                                                                        }

                                                                        while (currentIndex > 0) {
                                                                            val prevItem =
                                                                                currentList[currentIndex - 1]
                                                                            val prevHeight =
                                                                                (audioItemHeights[prevItem.id]
                                                                                    ?: 0).toFloat()
                                                                            if (prevHeight <= 0f || audioDragOffsetY >= -prevHeight / 2f) break
                                                                            history.moveAttachment(
                                                                                attachment.id,
                                                                                prevItem.id
                                                                            )
                                                                            audioDragOffsetY += prevHeight
                                                                            currentIndex--
                                                                            audioView.performHapticFeedback(
                                                                                tickConstant
                                                                            )
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                            .padding(4.dp)
                                                    )
                                                }
                                                AudioPlayerCard(
                                                    attachment = attachment,
                                                    playbackState = playbackState,
                                                    onTogglePlay = {
                                                        audioPlayback.togglePlay(
                                                            key = attachment.id,
                                                            filePath = file.absolutePath,
                                                            title = attachment.displayName,
                                                            knownDurationMs = attachment.durationMs
                                                        )
                                                    },
                                                    onSeekTo = { audioPlayback.seekTo(it) },
                                                    onRename = { newName ->
                                                        history.renameAttachment(
                                                            attachment.id,
                                                            newName
                                                        )
                                                    },
                                                    onRemove = {
                                                        if (playbackState.activeKey == attachment.id) {
                                                            audioPlayback.stop()
                                                        }
                                                        history.removeAttachment(attachment.id)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (note.references.isNotEmpty()) {
                                val refHaptics = LocalHapticFeedback.current
                                val refView = LocalView.current
                                val refItemHeights = remember { mutableStateMapOf<String, Int>() }
                                val latestRefs by rememberUpdatedState(note.references)
                                var draggingRefId by remember { mutableStateOf<String?>(null) }
                                var refDragOffsetY by remember { mutableFloatStateOf(0f) }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    note.references.forEach { ref ->
                                        key(ref.id) {
                                            val isMissing = ref.isTargetMissing
                                            val isInTrash = ref.isTargetInTrash
                                            val isDraggingRef = draggingRefId == ref.id
                                            val titleText = when {
                                                isMissing -> stringResource(R.string.editor_ref_missing)
                                                ref.targetTitle.isNotBlank() -> ref.targetTitle
                                                else -> null
                                            }
                                            val subtitleText = when {
                                                isMissing -> null
                                                isInTrash && ref.targetPreview.isNotBlank() ->
                                                    "${stringResource(R.string.editor_ref_in_trash)} · ${ref.targetPreview}"

                                                isInTrash -> stringResource(R.string.editor_ref_in_trash)
                                                ref.targetPreview.isNotBlank() -> ref.targetPreview
                                                else -> null
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .zIndex(if (isDraggingRef) 1f else 0f)
                                                    .onSizeChanged { size ->
                                                        refItemHeights[ref.id] = size.height
                                                    }
                                                    .graphicsLayer {
                                                        if (isDraggingRef) {
                                                            translationY = refDragOffsetY
                                                            scaleX = 1.02f
                                                            scaleY = 1.02f
                                                            shadowElevation = 8f
                                                        }
                                                    }
                                            ) {
                                                if (note.references.size > 1) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DragIndicator,
                                                        contentDescription = stringResource(R.string.editor_move_up),
                                                        tint = if (isDraggingRef) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .pointerInput(ref.id) {
                                                                detectVerticalDragGestures(
                                                                    onDragStart = {
                                                                        draggingRefId = ref.id
                                                                        refDragOffsetY = 0f
                                                                        refHaptics.performHapticFeedback(
                                                                            HapticFeedbackType.LongPress
                                                                        )
                                                                    },
                                                                    onDragEnd = {
                                                                        draggingRefId = null
                                                                        refDragOffsetY = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        draggingRefId = null
                                                                        refDragOffsetY = 0f
                                                                    },
                                                                    onVerticalDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        refDragOffsetY += dragAmount
                                                                        val currentList = latestRefs
                                                                        var currentIndex =
                                                                            currentList.indexOfFirst { it.id == ref.id }
                                                                        if (currentIndex < 0) return@detectVerticalDragGestures

                                                                        val tickConstant =
                                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                                                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                                            } else {
                                                                                HapticFeedbackConstants.CLOCK_TICK
                                                                            }

                                                                        while (currentIndex < currentList.lastIndex) {
                                                                            val nextItem =
                                                                                currentList[currentIndex + 1]
                                                                            val nextHeight =
                                                                                (refItemHeights[nextItem.id]
                                                                                    ?: 0).toFloat()
                                                                            if (nextHeight <= 0f || refDragOffsetY <= nextHeight / 2f) break
                                                                            history.moveReference(
                                                                                ref.id,
                                                                                nextItem.id
                                                                            )
                                                                            refDragOffsetY -= nextHeight
                                                                            currentIndex++
                                                                            refView.performHapticFeedback(
                                                                                tickConstant
                                                                            )
                                                                        }

                                                                        while (currentIndex > 0) {
                                                                            val prevItem =
                                                                                currentList[currentIndex - 1]
                                                                            val prevHeight =
                                                                                (refItemHeights[prevItem.id]
                                                                                    ?: 0).toFloat()
                                                                            if (prevHeight <= 0f || refDragOffsetY >= -prevHeight / 2f) break
                                                                            history.moveReference(
                                                                                ref.id,
                                                                                prevItem.id
                                                                            )
                                                                            refDragOffsetY += prevHeight
                                                                            currentIndex--
                                                                            refView.performHapticFeedback(
                                                                                tickConstant
                                                                            )
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                            .padding(4.dp)
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (isMissing) {
                                                        MaterialTheme.colorScheme.errorContainer.copy(
                                                            alpha = 0.45f
                                                        )
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { openReferencedNote(ref) }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(
                                                                start = 12.dp,
                                                                end = 4.dp,
                                                                top = 8.dp,
                                                                bottom = 8.dp
                                                            )
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isMissing) Icons.Outlined.Link else Icons.Outlined.Description,
                                                            contentDescription = null,
                                                            tint = if (isMissing) {
                                                                MaterialTheme.colorScheme.error
                                                            } else {
                                                                MaterialTheme.colorScheme.primary
                                                            },
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Spacer(Modifier.width(10.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            if (titleText != null) {
                                                                Text(
                                                                    text = titleText,
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    color = if (isMissing) {
                                                                        MaterialTheme.colorScheme.onErrorContainer
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurface
                                                                    },
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            if (subtitleText != null) {
                                                                Text(
                                                                    text = subtitleText,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = previewMaxLines,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        IconButton(onClick = {
                                                            history.removeReference(
                                                                ref.id
                                                            )
                                                        }) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Close,
                                                                contentDescription = stringResource(
                                                                    R.string.editor_ref_remove
                                                                ),
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Keep body field generously sized and clickable below without using weight inside verticalScroll.
                            val editorBodyStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = editorFontSizeSp.sp,
                                lineHeight = (editorFontSizeSp * 1.45f).sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 260.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = enterBodyInputMode
                                    )
                                    .padding(bottom = 32.dp)
                            ) {
                                PlainField(
                                    value = bodyFieldValue,
                                    onValueChange = { next ->
                                        val previous = bodyFieldValue
                                        bodyFieldValue = next
                                        if (next.text != note.body) {
                                            history.updateBody(
                                                body = next.text,
                                                selectionBefore = previous.selection.toEditorSelection(),
                                                selectionAfter = next.selection.toEditorSelection()
                                            )
                                        }
                                    },
                                    placeholder = stringResource(R.string.editor_body_hint),
                                    textStyle = editorBodyStyle,
                                    visualTransformation = highlightTransformation(EditorFieldKeys.BODY),
                                    singleLine = false,
                                    onTextLayout = { fieldTextLayouts[EditorFieldKeys.BODY] = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 220.dp)
                                        .focusRequester(bodyFocusRequester)
                                        .onGloballyPositioned {
                                            matchTargetCoords[EditorFieldKeys.BODY] = it
                                        }
                                )
                            }
                        }
                    }

                    SwipeableSnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                // Bottom toolbar sits strictly below the scrollable editor region so it never overlaps text input.
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp)
                    ) {
                        IconButton(onClick = { showInsertSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.editor_add_attachment)
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        IconButton(
                            onClick = { history.undo() },
                            enabled = uiState.canUndo
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = stringResource(R.string.action_undo)
                            )
                        }
                        IconButton(
                            onClick = { history.redo() },
                            enabled = uiState.canRedo
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = stringResource(R.string.action_redo)
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        IconButton(onClick = { showMenuSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = stringResource(R.string.editor_more_actions)
                            )
                        }
                    }
                }
            }
        }

        if (showInsertSheet) {
            ModalBottomSheet(
                onDismissRequest = { showInsertSheet = false },
                sheetState = androidx.compose.material3.rememberBottomSheetState(
                    initialValue = androidx.compose.material3.SheetValue.Hidden
                )
            ) {
                SheetActionRow(
                    icon = Icons.Outlined.Image,
                    label = stringResource(R.string.editor_insert_image),
                    onClick = {
                        showInsertSheet = false
                        onSuppressNextLock()
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Mic,
                    label = stringResource(R.string.editor_record_audio),
                    onClick = {
                        showInsertSheet = false
                        launchRecordAudio()
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.AudioFile,
                    label = stringResource(R.string.editor_pick_audio),
                    onClick = {
                        showInsertSheet = false
                        onSuppressNextLock()
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                SheetActionRow(
                    icon = Icons.Outlined.CheckBox,
                    label = stringResource(R.string.editor_insert_todo),
                    onClick = {
                        showInsertSheet = false
                        history.addTodoItem("")
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.CalendarMonth,
                    label = stringResource(R.string.editor_insert_days),
                    onClick = {
                        showInsertSheet = false
                        history.addDaysEntry(DaysEntry(targetEpochDay = DateUtils.todayEpochDay()))
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Link,
                    label = stringResource(R.string.editor_insert_note_ref),
                    onClick = {
                        showInsertSheet = false
                        refSearchQuery = ""
                        refDaysOnly = false
                        showRefPickerSheet = true
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        if (showRefPickerSheet) {
            Dialog(
                onDismissRequest = { showRefPickerSheet = false },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                NotePickerScreen(
                    query = refSearchQuery,
                    daysOnly = refDaysOnly,
                    notes = refCandidates,
                    noteFontSizeSp = homeFontSizeSp,
                    previewMaxLines = previewMaxLines,
                    resolveAttachmentFile = attachmentStore::fileFor,
                    onQueryChange = { refSearchQuery = it },
                    onToggleDaysOnly = { refDaysOnly = !refDaysOnly },
                    onNoteSelected = { candidate ->
                        val preview = candidate.bodyPreview.take(1600)
                        history.addReference(
                            NoteReference(
                                targetNoteId = candidate.id,
                                targetTitle = candidate.title,
                                targetPreview = preview
                            )
                        )
                        showRefPickerSheet = false
                    },
                    onClose = { showRefPickerSheet = false },
                    emptyText = stringResource(R.string.editor_ref_picker_empty),
                    searchPlaceholder = stringResource(R.string.editor_ref_picker_search)
                )
            }
        }

        if (showMenuSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMenuSheet = false },
                sheetState = androidx.compose.material3.rememberBottomSheetState(
                    initialValue = androidx.compose.material3.SheetValue.Hidden
                )
            ) {
                SheetActionRow(
                    icon = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    label = stringResource(
                        if (note.isPinned) R.string.editor_unpin_note else R.string.editor_pin_note
                    ),
                    onClick = {
                        showMenuSheet = false
                        history.togglePinned()
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Share,
                    label = stringResource(R.string.action_share),
                    onClick = {
                        showMenuSheet = false
                        shareCurrentNote()
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Image,
                    label = stringResource(R.string.editor_share_image),
                    onClick = {
                        showMenuSheet = false
                        onSuppressNextLock()
                        shareNoteImage()
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Image,
                    label = stringResource(R.string.editor_export_image),
                    onClick = {
                        showMenuSheet = false
                        onSuppressNextLock()
                        exportImageLauncher.launch(
                            NoteImageExporter.buildExportFileName(history.currentNote)
                        )
                    }
                )
                SheetActionRow(
                    icon = Icons.Outlined.Widgets,
                    label = stringResource(R.string.editor_pin_to_home),
                    onClick = {
                        showMenuSheet = false
                        scope.launch {
                            val current = history.currentNote
                            if (history.isDirty || !isExistingNote) {
                                repository.saveNote(
                                    current,
                                    runGc = false,
                                    touchUpdatedAt = history.isDirty
                                )
                            }
                            val pinned =
                                NoteWidgetProvider.requestPinNoteWidget(context, current.id)
                            if (!pinned) {
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.editor_pin_to_home_unsupported)
                                )
                            }
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                SheetActionRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(
                        if (isExistingNote) R.string.action_move_to_trash else R.string.action_discard
                    ),
                    tint = MaterialTheme.colorScheme.error,
                    onLongClick = if (isExistingNote) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenuSheet = false
                            showDeleteForeverDialog = true
                        }
                    } else {
                        null
                    },
                    onClick = {
                        showMenuSheet = false
                        movedToTrash = true
                        scope.launch {
                            val current = history.currentNote
                            if (isExistingNote) {
                                if (history.isDirty) {
                                    repository.saveNote(
                                        current,
                                        runGc = false,
                                        touchUpdatedAt = true
                                    )
                                }
                                repository.moveToTrash(listOf(current.id))
                                attachmentStore.clearProtectedHashes(history.trackedAttachmentHashes())
                                onRemindersChanged()
                                onMovedToTrash()
                            } else {
                                attachmentStore.clearProtectedHashes(history.trackedAttachmentHashes())
                                repository.deletePermanently(listOf(current.id))
                                attachmentStore.collectGarbage()
                                onRemindersChanged()
                                onDiscarded()
                            }
                        }
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        if (showRecorderDialog) {
            VoiceRecorderDialog(
                onSaved = { file ->
                    showRecorderDialog = false
                    scope.launch {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        attachmentStore.importFromFile(
                            sourceFile = file,
                            kind = AttachmentKind.AUDIO,
                            displayName = "voice_$stamp.m4a",
                            mimeType = "audio/mp4",
                            extension = "m4a",
                            deleteSource = true
                        ).onSuccess { attachment ->
                            history.addAttachment(attachment)
                        }.onFailure {
                            snackbarHostState.showSnackbar(resources.getString(R.string.editor_import_failed))
                        }
                    }
                },
                onError = { message ->
                    scope.launch { snackbarHostState.showSnackbar(message) }
                },
                onDismiss = { showRecorderDialog = false }
            )
        }

        if (showDeleteForeverDialog) {
            ConfirmActionDialog(
                title = stringResource(R.string.editor_delete_forever_title),
                body = stringResource(R.string.editor_delete_forever_body),
                confirmLabel = stringResource(R.string.action_delete_forever),
                destructive = true,
                onConfirm = {
                    showDeleteForeverDialog = false
                    movedToTrash = true
                    scope.launch {
                        val current = history.currentNote
                        attachmentStore.clearProtectedHashes(history.trackedAttachmentHashes())
                        if (isExistingNote) {
                            repository.deletePermanently(listOf(current.id))
                        } else {
                            attachmentStore.collectGarbage()
                        }
                        onRemindersChanged()
                        onDeletedForever()
                    }
                },
                onDismiss = { showDeleteForeverDialog = false }
            )
        }

        viewingImage?.let { activeImage ->
            val file = attachmentStore.fileFor(activeImage)
            ZoomableImageViewer(
                file = file,
                contentDescription = activeImage.displayName,
                onDismiss = { viewingImage = null }
            )
        }
    }
}

@Composable
private fun EditorSearchBar(
    query: String,
    matchCount: Int,
    activeIndex: Int,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp)
        ) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.editor_search_hint)) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
            )
            if (query.isNotEmpty()) {
                Text(
                    text = if (matchCount == 0) {
                        stringResource(R.string.editor_search_no_matches)
                    } else {
                        "${activeIndex + 1}/$matchCount"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            IconButton(onClick = onPrevious, enabled = matchCount > 0) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.editor_search_prev)
                )
            }
            IconButton(onClick = onNext, enabled = matchCount > 0) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.editor_search_next)
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close)
                )
            }
        }
    }
}

private class HighlightSearchTransformation(
    private val query: String,
    private val activeRange: IntRange?,
    private val matchBg: Color,
    private val matchFg: Color,
    private val activeBg: Color,
    private val activeFg: Color
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (query.isEmpty() || raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val lowerRaw = raw.lowercase()
        val lowerQuery = query.lowercase()
        val annotated = buildAnnotatedString {
            append(raw)
            var searchFrom = 0
            while (searchFrom <= lowerRaw.length - lowerQuery.length) {
                val found = lowerRaw.indexOf(lowerQuery, searchFrom)
                if (found < 0) break
                val end = found + lowerQuery.length
                val isActive =
                    activeRange != null && activeRange.first == found && activeRange.last + 1 == end
                addStyle(
                    SpanStyle(
                        background = if (isActive) activeBg else matchBg,
                        color = if (isActive) activeFg else matchFg
                    ),
                    start = found,
                    end = end
                )
                searchFrom = end
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

private fun collectMatches(
    note: NoteDetail,
    orderedBlockKeys: List<String>,
    query: String
): List<EditorMatch> {
    val result = mutableListOf<EditorMatch>()
    val lowerQuery = query.lowercase()

    fun scan(fieldKey: String, text: String) {
        if (text.isEmpty() || lowerQuery.isEmpty()) return
        val lowerText = text.lowercase()
        var from = 0
        while (from <= lowerText.length - lowerQuery.length) {
            val idx = lowerText.indexOf(lowerQuery, from)
            if (idx < 0) break
            result.add(EditorMatch(fieldKey, idx, idx + lowerQuery.length))
            from = idx + lowerQuery.length
        }
    }

    scan(EditorFieldKeys.TITLE, note.title)
    val daysByKey = note.daysEntries.associateBy { EditorBlockKeys.daysKey(it.id) }
    orderedBlockKeys.forEach { key ->
        if (key == EditorBlockKeys.TODO_LIST) {
            note.todoItems.forEach { item ->
                scan("${EditorFieldKeys.TODO_PREFIX}${item.id}", item.text)
            }
        } else {
            daysByKey[key]?.let { entry ->
                scan("${EditorFieldKeys.DAYS_PREFIX}${entry.id}", entry.label)
            }
        }
    }
    scan(EditorFieldKeys.BODY, note.body)
    return result
}

private fun TextRange.toEditorSelection(): EditorSelection =
    EditorSelection(start = start, end = end)

private fun EditorSelection.toTextRange(maxLength: Int): TextRange {
    val safe = clamped(maxLength)
    return TextRange(start = safe.start, end = safe.end)
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (text: String, selectionBefore: EditorSelection, selectionAfter: EditorSelection) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean,
    fieldKey: String? = null,
    cursorRestoration: EditorCursorRestoration? = null,
    onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    var textFieldValueState by remember {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }
    var lastAppliedRevision by remember { mutableLongStateOf(0L) }

    LaunchedEffect(value, cursorRestoration) {
        if (fieldKey != null &&
            cursorRestoration != null &&
            cursorRestoration.revision != lastAppliedRevision &&
            cursorRestoration.cursor.fieldKey == fieldKey
        ) {
            lastAppliedRevision = cursorRestoration.revision
            textFieldValueState = TextFieldValue(
                text = value,
                selection = cursorRestoration.cursor.selection.toTextRange(value.length),
                composition = null
            )
            runCatching { focusRequester.requestFocus() }
        } else if (textFieldValueState.text != value) {
            val clamped = textFieldValueState.selection.end.coerceIn(0, value.length)
            textFieldValueState = TextFieldValue(
                text = value,
                selection = TextRange(clamped),
                composition = null
            )
        }
    }

    PlainField(
        value = textFieldValueState,
        onValueChange = { newValue ->
            val oldValue = textFieldValueState
            textFieldValueState = newValue
            if (oldValue.text != newValue.text) {
                onValueChange(
                    newValue.text,
                    oldValue.selection.toEditorSelection(),
                    newValue.selection.toEditorSelection()
                )
            }
        },
        placeholder = placeholder,
        textStyle = textStyle,
        visualTransformation = visualTransformation,
        singleLine = singleLine,
        onTextLayout = onTextLayout,
        modifier = modifier.focusRequester(focusRequester)
    )
}

@Composable
private fun PlainField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean,
    onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (value.text.isEmpty()) {
            Text(
                text = placeholder,
                style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = textStyle,
            visualTransformation = visualTransformation,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = singleLine,
            onTextLayout = onTextLayout,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TodoSection(
    items: List<TodoItem>,
    showBlockReorderControls: Boolean,
    blockDragHandleModifier: Modifier? = null,
    isBlockDragging: Boolean = false,
    itemVisualTransformation: (String) -> VisualTransformation,
    fontSizeSp: Int,
    cursorRestoration: EditorCursorRestoration? = null,
    onToggle: (String) -> Unit,
    onTextChange: (String, String, EditorSelection, EditorSelection) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onAddItem: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (showBlockReorderControls) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 8.dp, bottom = 2.dp)
                ) {
                    if (blockDragHandleModifier != null) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = stringResource(R.string.editor_move_up),
                            tint = if (isBlockDragging) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = blockDragHandleModifier
                        )
                    }
                    Text(
                        text = stringResource(R.string.editor_todo_section_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val haptics = LocalHapticFeedback.current
            val view = LocalView.current
            val itemHeights = remember { mutableStateMapOf<String, Int>() }
            val latestItems by rememberUpdatedState(items)
            val latestOnMoveItem by rememberUpdatedState(onMoveItem)
            var draggingId by remember { mutableStateOf<String?>(null) }
            var dragOffsetY by remember { mutableFloatStateOf(0f) }

            items.forEachIndexed { _, item ->
                key(item.id) {
                    val isDragging = draggingId == item.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .onSizeChanged { size -> itemHeights[item.id] = size.height }
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                    shadowElevation = 8f
                                }
                            }
                    ) {
                        if (items.size > 1) {
                            Icon(
                                imageVector = Icons.Rounded.DragIndicator,
                                contentDescription = stringResource(R.string.editor_move_up),
                                tint = if (isDragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .size(28.dp)
                                    .pointerInput(item.id) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                draggingId = item.id
                                                dragOffsetY = 0f
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = {
                                                draggingId = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingId = null
                                                dragOffsetY = 0f
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount
                                                val currentList = latestItems
                                                var currentIndex =
                                                    currentList.indexOfFirst { it.id == item.id }
                                                if (currentIndex < 0) return@detectVerticalDragGestures

                                                val tickConstant =
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                    } else {
                                                        HapticFeedbackConstants.CLOCK_TICK
                                                    }

                                                while (currentIndex < currentList.lastIndex) {
                                                    val nextItem = currentList[currentIndex + 1]
                                                    val nextHeight =
                                                        (itemHeights[nextItem.id] ?: 0).toFloat()
                                                    if (nextHeight <= 0f || dragOffsetY <= nextHeight / 2f) break
                                                    latestOnMoveItem(currentIndex, currentIndex + 1)
                                                    dragOffsetY -= nextHeight
                                                    currentIndex++
                                                    view.performHapticFeedback(tickConstant)
                                                }

                                                while (currentIndex > 0) {
                                                    val prevItem = currentList[currentIndex - 1]
                                                    val prevHeight =
                                                        (itemHeights[prevItem.id] ?: 0).toFloat()
                                                    if (prevHeight <= 0f || dragOffsetY >= -prevHeight / 2f) break
                                                    latestOnMoveItem(currentIndex, currentIndex - 1)
                                                    dragOffsetY += prevHeight
                                                    currentIndex--
                                                    view.performHapticFeedback(tickConstant)
                                                }
                                            }
                                        )
                                    }
                                    .padding(4.dp)
                            )
                        }
                        Checkbox(
                            checked = item.isDone,
                            onCheckedChange = { onToggle(item.id) }
                        )
                        PlainField(
                            value = item.text,
                            onValueChange = { text, selectionBefore, selectionAfter ->
                                onTextChange(item.id, text, selectionBefore, selectionAfter)
                            },
                            placeholder = stringResource(R.string.editor_todo_item_hint),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = if (item.isDone) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.45f).sp,
                                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            visualTransformation = itemVisualTransformation(item.id),
                            singleLine = false,
                            fieldKey = EditorFieldKeys.todoKey(item.id),
                            cursorRestoration = cursorRestoration,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onRemove(item.id) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.editor_remove_block),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            TextButton(onClick = onAddItem) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.editor_todo_add_item))
            }
        }
    }
}

@Composable
private fun ImageAttachmentsGrid(
    images: List<NoteAttachment>,
    resolveFile: (NoteAttachment) -> File,
    onOpenImage: (NoteAttachment) -> Unit,
    onRemoveImage: (NoteAttachment) -> Unit,
    onMoveImage: (fromId: String, toId: String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val latestImages by rememberUpdatedState(images)
    val latestOnMoveImage by rememberUpdatedState(onMoveImage)
    val itemBounds = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragStartCenter by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val rows = remember(images) { images.chunked(2) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { pair ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                pair.forEach { attachment ->
                    key(attachment.id) {
                        val file = remember(attachment) { resolveFile(attachment) }
                        val isDragging = draggingId == attachment.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(if (pair.size == 1) 1.6f else 1f)
                                .zIndex(if (isDragging) 1f else 0f)
                                .onGloballyPositioned { coords ->
                                    itemBounds[attachment.id] = androidx.compose.ui.geometry.Rect(
                                        offset = coords.positionInRoot(),
                                        size = androidx.compose.ui.geometry.Size(
                                            coords.size.width.toFloat(),
                                            coords.size.height.toFloat()
                                        )
                                    )
                                }
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                        scaleX = 1.04f
                                        scaleY = 1.04f
                                        shadowElevation = 10f
                                    }
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (images.size > 1) {
                                        Modifier.pointerInput(attachment.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingId = attachment.id
                                                    dragOffset =
                                                        androidx.compose.ui.geometry.Offset.Zero
                                                    dragStartCenter =
                                                        itemBounds[attachment.id]?.center
                                                            ?: androidx.compose.ui.geometry.Offset.Zero
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragEnd = {
                                                    draggingId = null
                                                    dragOffset =
                                                        androidx.compose.ui.geometry.Offset.Zero
                                                },
                                                onDragCancel = {
                                                    draggingId = null
                                                    dragOffset =
                                                        androidx.compose.ui.geometry.Offset.Zero
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffset += dragAmount
                                                    val pointerCenter = dragStartCenter + dragOffset
                                                    val target =
                                                        latestImages.firstOrNull { candidate ->
                                                            candidate.id != attachment.id &&
                                                                    itemBounds[candidate.id]?.contains(
                                                                        pointerCenter
                                                                    ) == true
                                                        } ?: return@detectDragGesturesAfterLongPress
                                                    val targetCenter = itemBounds[target.id]?.center
                                                        ?: return@detectDragGesturesAfterLongPress
                                                    latestOnMoveImage(attachment.id, target.id)
                                                    dragOffset = pointerCenter - targetCenter
                                                    dragStartCenter = targetCenter
                                                    val tickConstant =
                                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                                        } else {
                                                            HapticFeedbackConstants.CLOCK_TICK
                                                        }
                                                    view.performHapticFeedback(tickConstant)
                                                }
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onOpenImage(attachment) }
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = attachment.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(28.dp)
                            ) {
                                IconButton(
                                    onClick = { onRemoveImage(attachment) },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.editor_remove_block),
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (pair.size == 1 && images.size > 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    ListItem(
        leadingContent = {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
        },
        modifier = clickModifier
    ) {
        Text(
            text = label,
            color = tint,
            fontWeight = FontWeight.Medium
        )
    }
}
