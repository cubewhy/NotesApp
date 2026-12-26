package dev.cubewhy.notesapp.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.fragment.app.FragmentActivity
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.AppInfo
import dev.cubewhy.notesapp.core.AppPreferences
import dev.cubewhy.notesapp.core.BiometricHelper
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.core.UserSettings
import dev.cubewhy.notesapp.data.AttachmentStore
import dev.cubewhy.notesapp.data.AutoBackupWorker
import dev.cubewhy.notesapp.data.BackupManager
import dev.cubewhy.notesapp.data.ImportResult
import dev.cubewhy.notesapp.data.ReleaseInfo
import dev.cubewhy.notesapp.data.importer.ExternalImportManager
import dev.cubewhy.notesapp.data.importer.ExternalImportResult
import dev.cubewhy.notesapp.data.importer.ExternalNoteImporter
import dev.cubewhy.notesapp.data.UpdateChecker
import dev.cubewhy.notesapp.data.ViewMode
import dev.cubewhy.notesapp.ui.components.ConfirmActionDialog
import dev.cubewhy.notesapp.ui.components.SwipeableSnackbarHost
import kotlinx.coroutines.launch
import androidx.core.net.toUri
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.cubewhy.notesapp.core.HomePreviewTextColor
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.outlined.AspectRatio

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    preferences: AppPreferences,
    backupManager: BackupManager,
    externalImportManager: ExternalImportManager,
    attachmentStore: AttachmentStore,
    onSetAuthenticating: (Boolean) -> Unit,
    onSuppressNextLock: () -> Unit,
    onDataRestored: () -> Unit,
    onOpenAbout: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var storedFileCount by remember { mutableIntStateOf(0) }
    var isWorking by remember { mutableStateOf(false) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    var showPasswordDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportPasswordDialog by remember { mutableStateOf(false) }
    var showImportConfirmDialog by remember { mutableStateOf(false) }

    var showExternalAppPickerDialog by remember { mutableStateOf(false) }
    var selectedExternalImporter by remember { mutableStateOf<ExternalNoteImporter?>(null) }
    var pendingExternalImportUri by remember { mutableStateOf<Uri?>(null) }
    var showExternalImportPasswordDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        storedFileCount = attachmentStore.countStoredFiles()
    }

    val pickBackupDirLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        preferences.setBackupDirUri(uri.toString())
        if (settings.autoBackupEnabled) {
            AutoBackupWorker.schedule(context, true)
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorking = true
            val password = preferences.getBackupPassword()
            backupManager.exportToUri(uri, password)
                .onSuccess {
                    preferences.setLastBackupAt(System.currentTimeMillis())
                    isWorking = false
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_backup_success))
                }
                .onFailure { err ->
                    isWorking = false
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_backup_failed, err.message ?: "unknown")
                    )
                }
        }
    }

    fun executeImport(uri: Uri, password: String) {
        scope.launch {
            isWorking = true
            when (val res = backupManager.importFromUri(uri, password)) {
                ImportResult.Success -> {
                    storedFileCount = attachmentStore.countStoredFiles()
                    onDataRestored()
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_import_success))
                }
                ImportResult.WrongPassword -> {
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_import_wrong_password))
                }
                is ImportResult.Error -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_import_failed, res.message)
                    )
                }
            }
            pendingImportUri = null
            isWorking = false
        }
    }

    fun executeExternalImport(importer: ExternalNoteImporter, uri: Uri, password: String) {
        scope.launch {
            isWorking = true
            when (val res = externalImportManager.importFromUri(importer, uri, password)) {
                is ExternalImportResult.Success -> {
                    storedFileCount = attachmentStore.countStoredFiles()
                    onDataRestored()
                    val sourceName = resources.getString(importer.displayNameRes)
                    isWorking = false
                    snackbarHostState.showSnackbar(
                        resources.getString(
                            R.string.settings_external_import_success,
                            res.summary.importedNotes,
                            res.summary.importedAttachments,
                            sourceName
                        )
                    )
                }

                ExternalImportResult.WrongPassword -> {
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_import_wrong_password))
                }

                is ExternalImportResult.Error -> {
                    isWorking = false
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_external_import_failed, res.message)
                    )
                }
            }
            pendingExternalImportUri = null
            selectedExternalImporter = null
        }
    }

    val externalImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val importer = selectedExternalImporter
        if (uri == null || importer == null) {
            selectedExternalImporter = null
            return@rememberLauncherForActivityResult
        }
        pendingExternalImportUri = uri
        scope.launch {
            isWorking = true
            externalImportManager.requiresPassword(importer, uri)
                .onSuccess { encrypted ->
                    isWorking = false
                    if (encrypted) {
                        showExternalImportPasswordDialog = true
                    } else {
                        executeExternalImport(importer, uri, "")
                    }
                }
                .onFailure { err ->
                    isWorking = false
                    pendingExternalImportUri = null
                    selectedExternalImporter = null
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_external_import_failed, err.message ?: "unknown")
                    )
                }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pendingImportUri = uri
        scope.launch {
            isWorking = true
            backupManager.isArchiveEncrypted(uri)
                .onSuccess { encrypted ->
                    isWorking = false
                    if (encrypted) {
                        showImportPasswordDialog = true
                    } else {
                        showImportConfirmDialog = true
                    }
                }
                .onFailure { err ->
                    isWorking = false
                    pendingImportUri = null
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_import_failed, err.message ?: "unknown")
                    )
                }
        }
    }

    fun requestAppLockToggle(targetEnabled: Boolean) {
        if (activity == null) return
        if (!BiometricHelper.canAuthenticate(context)) {
            scope.launch {
                snackbarHostState.showSnackbar(resources.getString(R.string.settings_app_lock_unavailable))
            }
            return
        }
        onSetAuthenticating(true)
        val title = resources.getString(
            if (targetEnabled) R.string.settings_auth_title_enable else R.string.settings_auth_title_disable
        )
        BiometricHelper.authenticate(
            activity = activity,
            title = title,
            subtitle = resources.getString(R.string.settings_auth_subtitle),
            onSuccess = {
                onSetAuthenticating(false)
                preferences.setAppLockEnabled(targetEnabled)
            },
            onFailure = {
                onSetAuthenticating(false)
                scope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_auth_failed))
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SwipeableSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = { Text(stringResource(R.string.nav_settings)) },
                actions = {
                    if (isWorking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(20.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
        ) {
            SettingsSectionHeader(stringResource(R.string.settings_section_display))
            ListItem(
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ViewAgenda,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingContent = {
                    val modes = listOf(
                        ViewMode.LIST to R.string.settings_view_list,
                        ViewMode.GRID to R.string.settings_view_grid
                    )
                    SingleChoiceSegmentedButtonRow {
                        modes.forEachIndexed { index, [mode, labelRes] ->
                            SegmentedButton(
                                selected = settings.viewMode == mode,
                                onClick = { preferences.setViewMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                icon = {},
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.settings_view_mode))
            }

            SwitchSettingRow(
                icon = Icons.Outlined.Contrast,
                title = stringResource(R.string.settings_pure_black),
                subtitle = stringResource(R.string.settings_pure_black_desc),
                checked = settings.pureBlackDark,
                onCheckedChange = { preferences.setPureBlackDark(it) }
            )
            SliderSettingRow(
                icon = Icons.Outlined.FormatSize,
                title = stringResource(R.string.settings_editor_font_size),
                valueLabel = stringResource(R.string.settings_editor_font_size_value, settings.editorFontSizeSp),
                value = settings.editorFontSizeSp,
                min = AppPreferences.MIN_EDITOR_FONT_SIZE_SP,
                max = AppPreferences.MAX_EDITOR_FONT_SIZE_SP,
                onValueChange = { preferences.setEditorFontSizeSp(it) },
                dragPreview = {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_editor_font_preview),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = settings.editorFontSizeSp.sp,
                                lineHeight = (settings.editorFontSizeSp * 1.45f).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            )
            SliderSettingRow(
                icon = Icons.Outlined.TextFields,
                title = stringResource(R.string.settings_home_font_size),
                valueLabel = stringResource(R.string.settings_editor_font_size_value, settings.homeFontSizeSp),
                value = settings.homeFontSizeSp,
                min = AppPreferences.MIN_HOME_FONT_SIZE_SP,
                max = AppPreferences.MAX_HOME_FONT_SIZE_SP,
                onValueChange = { preferences.setHomeFontSizeSp(it) },
                dragPreview = {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_home_font_preview_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (settings.homeFontSizeSp + 2).sp,
                                    lineHeight = ((settings.homeFontSizeSp + 2) * 1.35f).sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_home_font_preview_body),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = settings.homeFontSizeSp.sp,
                                    lineHeight = (settings.homeFontSizeSp * 1.42f).sp
                                ),
                                color = resolveHomePreviewTextColor(settings.homePreviewTextColor)
                            )
                        }
                    }
                }
            )
            SliderSettingRow(
                icon = Icons.AutoMirrored.Outlined.ShortText,
                title = stringResource(R.string.settings_preview_lines),
                valueLabel = stringResource(R.string.settings_preview_lines_value, settings.previewMaxLines),
                value = settings.previewMaxLines,
                min = AppPreferences.MIN_PREVIEW_MAX_LINES,
                max = AppPreferences.MAX_PREVIEW_MAX_LINES,
                onValueChange = { preferences.setPreviewMaxLines(it) }
            )
            HomePreviewColorSettingRow(
                selected = settings.homePreviewTextColor,
                onSelect = { preferences.setHomePreviewTextColor(it) }
            )
            SliderSettingRow(
                icon = Icons.Outlined.AspectRatio,
                title = stringResource(R.string.settings_fullscreen_days_max_height),
                valueLabel = stringResource(
                    R.string.settings_fullscreen_days_max_height_value,
                    settings.fullscreenDaysMaxHeightPx
                ),
                value = settings.fullscreenDaysMaxHeightPx,
                min = AppPreferences.MIN_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
                max = AppPreferences.MAX_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
                step = AppPreferences.STEP_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
                onValueChange = { preferences.setFullscreenDaysMaxHeightPx(it) },
                dragPreview = {
                    val previewWidth = 96.dp
                    val previewHeight = previewWidth * (settings.fullscreenDaysMaxHeightPx / 1440f)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomCenter,
                                modifier = Modifier
                                    .width(previewWidth)
                                    .height(previewHeight)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(10.dp)
                                    )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0x99000000))
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.days_today),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = "1440 × ${settings.fullscreenDaysMaxHeightPx} px",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.TextFields,
                title = stringResource(R.string.settings_export_watermark),
                subtitle = settings.exportWatermark.ifBlank {
                    stringResource(R.string.settings_export_watermark_disabled)
                },
                onClick = { showWatermarkDialog = true }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingsSectionHeader(stringResource(R.string.settings_section_security))
            SwitchSettingRow(
                icon = Icons.Outlined.NoPhotography,
                title = stringResource(R.string.settings_block_screenshots),
                subtitle = stringResource(R.string.settings_block_screenshots_desc),
                checked = settings.blockScreenshots,
                onCheckedChange = { preferences.setBlockScreenshots(it) }
            )
            SwitchSettingRow(
                icon = Icons.Outlined.Fingerprint,
                title = stringResource(R.string.settings_app_lock),
                subtitle = stringResource(R.string.settings_app_lock_desc),
                checked = settings.appLockEnabled,
                onCheckedChange = { next -> requestAppLockToggle(next) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingsSectionHeader(stringResource(R.string.settings_section_backup))
            SwitchSettingRow(
                icon = Icons.Outlined.Schedule,
                title = stringResource(R.string.settings_auto_backup),
                subtitle = stringResource(R.string.settings_auto_backup_desc),
                checked = settings.autoBackupEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && settings.backupDirUri == null) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                resources.getString(R.string.settings_backup_dir_pick_hint)
                            )
                        }
                        onSuppressNextLock()
                        pickBackupDirLauncher.launch(null)
                    } else {
                        preferences.setAutoBackupEnabled(enabled)
                        AutoBackupWorker.schedule(context, enabled)
                    }
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.FolderOpen,
                title = stringResource(R.string.settings_backup_dir),
                subtitle = settings.backupDirUri?.let { it.toUri().lastPathSegment ?: it }
                    ?: stringResource(R.string.settings_backup_dir_unset),
                onClick = {
                    onSuppressNextLock()
                    pickBackupDirLauncher.launch(null)
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.Key,
                title = stringResource(R.string.settings_backup_password),
                subtitle = stringResource(
                    if (settings.hasBackupPassword) R.string.settings_backup_password_set
                    else R.string.settings_backup_password_unset
                ),
                onClick = { showPasswordDialog = true }
            )
            ActionSettingRow(
                icon = Icons.Outlined.Upload,
                title = stringResource(R.string.settings_export_zip),
                subtitle = if (settings.lastBackupAt > 0L) {
                    stringResource(R.string.settings_last_backup, DateUtils.formatDateTime(settings.lastBackupAt))
                } else {
                    stringResource(R.string.settings_export_zip_desc)
                },
                onClick = {
                    if (!isWorking) {
                        onSuppressNextLock()
                        exportZipLauncher.launch(backupManager.buildBackupFileName())
                    }
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.Download,
                title = stringResource(R.string.settings_import_zip),
                subtitle = stringResource(R.string.settings_import_zip_desc),
                onClick = {
                    if (!isWorking) {
                        onSuppressNextLock()
                        importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.MoveToInbox,
                title = stringResource(R.string.settings_import_other_app),
                subtitle = stringResource(R.string.settings_import_other_app_desc),
                onClick = {
                    if (!isWorking) {
                        showExternalAppPickerDialog = true
                    }
                }
            )
            ActionSettingRow(
                icon = Icons.Outlined.CleaningServices,
                title = stringResource(R.string.settings_storage_gc),
                subtitle = stringResource(R.string.settings_storage_gc_desc, storedFileCount),
                onClick = {
                    scope.launch {
                        val removed = attachmentStore.collectGarbage()
                        storedFileCount = attachmentStore.countStoredFiles()
                        snackbarHostState.showSnackbar(
                            resources.getString(R.string.settings_storage_gc_done, removed)
                        )
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingsSectionHeader(stringResource(R.string.settings_section_updates))
            SwitchSettingRow(
                icon = Icons.Outlined.SystemUpdate,
                title = stringResource(R.string.settings_auto_check_updates),
                subtitle = null,
                checked = settings.autoCheckUpdates,
                onCheckedChange = { preferences.setAutoCheckUpdates(it) }
            )
            ActionSettingRow(
                icon = Icons.Outlined.SystemUpdate,
                title = stringResource(
                    if (checkingUpdates) R.string.settings_checking_updates
                    else R.string.settings_check_updates_now
                ),
                subtitle = null,
                onClick = {
                    if (checkingUpdates) return@ActionSettingRow
                    checkingUpdates = true
                    val currentVersion = AppInfo.versionName(context)
                    scope.launch {
                        UpdateChecker.checkLatest(currentVersion)
                            .onSuccess { release ->
                                if (release.isNewer) {
                                    availableRelease = release
                                } else {
                                    snackbarHostState.showSnackbar(
                                        resources.getString(R.string.settings_up_to_date, currentVersion)
                                    )
                                }
                            }
                            .onFailure { err ->
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.settings_update_failed, err.message ?: "error")
                                )
                            }
                        checkingUpdates = false
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingsSectionHeader(stringResource(R.string.settings_section_about))
            val version = remember { AppInfo.versionName(context) }
            ActionSettingRow(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.nav_about),
                subtitle = stringResource(R.string.settings_about_desc, version),
                onClick = onOpenAbout
            )

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPasswordDialog) {
        SetBackupPasswordDialog(
            hasExisting = settings.hasBackupPassword,
            onSave = { pw ->
                preferences.setBackupPassword(pw)
                showPasswordDialog = false
            },
            onDismiss = { showPasswordDialog = false }
        )
    }

    if (showWatermarkDialog) {
        var draft by remember(settings.exportWatermark) { mutableStateOf(settings.exportWatermark) }
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            title = { Text(stringResource(R.string.settings_export_watermark)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text(stringResource(R.string.settings_export_watermark_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.settings_export_watermark_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        preferences.setExportWatermark(draft)
                        showWatermarkDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (draft.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                preferences.setExportWatermark("")
                                showWatermarkDialog = false
                            }
                        ) {
                            Text(stringResource(R.string.settings_export_watermark_clear))
                        }
                    }
                    TextButton(onClick = { showWatermarkDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }

    if (showImportPasswordDialog && pendingImportUri != null) {
        EnterPasswordDialog(
            onConfirm = { pw ->
                showImportPasswordDialog = false
                pendingImportUri?.let { uri -> executeImport(uri, pw) }
            },
            onDismiss = {
                showImportPasswordDialog = false
                pendingImportUri = null
            }
        )
    }

    if (showImportConfirmDialog && pendingImportUri != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.settings_import_confirm_title),
            body = stringResource(R.string.settings_import_confirm_body),
            confirmLabel = stringResource(R.string.action_confirm),
            destructive = true,
            onConfirm = {
                showImportConfirmDialog = false
                pendingImportUri?.let { uri -> executeImport(uri, "") }
            },
            onDismiss = {
                showImportConfirmDialog = false
                pendingImportUri = null
            }
        )
    }

    if (showExternalAppPickerDialog) {
        AlertDialog(
            onDismissRequest = { showExternalAppPickerDialog = false },
            title = { Text(stringResource(R.string.settings_import_other_app_picker_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    externalImportManager.importers.forEach { importer ->
                        ListItem(
                            supportingContent = { Text(stringResource(importer.descriptionRes)) },
                            modifier = Modifier.clickable {
                                showExternalAppPickerDialog = false
                                selectedExternalImporter = importer
                                onSuppressNextLock()
                                externalImportLauncher.launch(importer.supportedMimeTypes)
                            }
                        ) {
                            Text(stringResource(importer.displayNameRes))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExternalAppPickerDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showExternalImportPasswordDialog && pendingExternalImportUri != null && selectedExternalImporter != null) {
        EnterPasswordDialog(
            title = stringResource(R.string.settings_external_import_password_title),
            description = stringResource(R.string.settings_external_import_password_desc),
            onConfirm = { password ->
                showExternalImportPasswordDialog = false
                val importer = selectedExternalImporter
                val uri = pendingExternalImportUri
                if (importer != null && uri != null) {
                    executeExternalImport(importer, uri, password)
                }
            },
            onDismiss = {
                showExternalImportPasswordDialog = false
                pendingExternalImportUri = null
                selectedExternalImporter = null
            }
        )
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { availableRelease = null },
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
                        availableRelease = null
                        onSuppressNextLock()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, release.htmlUrl.toUri()))
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_update_available_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { availableRelease = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun SliderSettingRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int = 1,
    onValueChange: (Int) -> Unit,
    dragPreview: (@Composable () -> Unit)? = null
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isInteracting = isDragged || isPressed
    var showPreview by remember { mutableStateOf(false) }
    var sliderWidthPx by remember { mutableIntStateOf(0) }
    val previewTransition = remember { MutableTransitionState(false) }
    previewTransition.targetState = showPreview

    LaunchedEffect(isInteracting) {
        if (isInteracting) {
            showPreview = true
        } else if (showPreview) {
            delay(450L.milliseconds)
            showPreview = false
        }
    }

    val gapPx = with(density) { 8.dp.roundToPx() }
    val previewPositionProvider = remember(gapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val x = anchorBounds.left.coerceIn(
                    0,
                    (windowSize.width - popupContentSize.width).coerceAtLeast(0)
                )
                val aboveY = anchorBounds.top - popupContentSize.height - gapPx
                val y = if (aboveY >= 0) aboveY else (anchorBounds.bottom + gapPx)
                return IntOffset(x, y)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .onSizeChanged { sliderWidthPx = it.width }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.size(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val safeStep = step.coerceAtLeast(1)
        val sliderState = remember(min, max, safeStep) {
            androidx.compose.material3.SliderState(
                value = value.toFloat(),
                steps = ((max - min) / safeStep - 1).coerceAtLeast(0),
                trackRange = min.toFloat()..max.toFloat()
            )
        }
        if (sliderState.value != value.toFloat()) {
            sliderState.value = value.toFloat()
        }
        Slider(
                state = sliderState,
                onValueChange = { raw ->
                    sliderState.value = raw
                    showPreview = true
                    val stepIndex = ((raw - min) / safeStep).roundToInt()
                    val snapped = (min + stepIndex * safeStep).coerceIn(min, max)
                    if (snapped != value) {
                        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                        } else {
                            HapticFeedbackConstants.CLOCK_TICK
                        }
                        view.performHapticFeedback(constant)
                        onValueChange(snapped)
                    }
                },
                interactionSource = interactionSource,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (dragPreview != null && (previewTransition.currentState || previewTransition.targetState)) {
                Popup(
                    popupPositionProvider = previewPositionProvider,
                    properties = PopupProperties(
                        focusable = false,
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false
                    )

                ) {
                    AnimatedVisibility(
                        visibleState = previewTransition,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(150))
                    ) {
                        Box(
                            modifier = if (sliderWidthPx > 0) {
                                Modifier.width(with(density) { sliderWidthPx.toDp() })
                            } else {
                                Modifier.fillMaxWidth()
                            }
                        ) {
                            dragPreview()
                        }
                    }
                }
            }
    }
}

@Composable
private fun SwitchSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        supportingContent = if (!subtitle.isNullOrBlank()) {
            { Text(subtitle) }
        } else null,
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    ) {
        Text(title)
    }
}

@Composable
private fun ActionSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    ListItem(
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        supportingContent = if (!subtitle.isNullOrBlank()) {
            { Text(subtitle) }
        } else null,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(title)
    }
}

@Composable
private fun SetBackupPasswordDialog(
    hasExisting: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_backup_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_backup_password_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        mismatch = false
                    },
                    label = { Text(stringResource(R.string.settings_backup_password_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = it
                        mismatch = false
                    },
                    label = { Text(stringResource(R.string.settings_backup_password_confirm_hint)) },
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text(stringResource(R.string.settings_backup_password_mismatch)) }
                    } else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (password != confirm) {
                        mismatch = true
                    } else {
                        onSave(password)
                    }
                }
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasExisting) {
                    TextButton(onClick = { onSave("") }) {
                        Text(
                            text = stringResource(R.string.settings_backup_password_clear),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

@Composable
private fun EnterPasswordDialog(
    title: String = stringResource(R.string.settings_import_password_title),
    description: String = stringResource(R.string.settings_import_password_desc),
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.settings_backup_password_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun resolveHomePreviewTextColor(color: HomePreviewTextColor): Color = when (color) {
    HomePreviewTextColor.ON_SURFACE_VARIANT -> MaterialTheme.colorScheme.onSurfaceVariant
    HomePreviewTextColor.ON_SURFACE -> MaterialTheme.colorScheme.onSurface
    HomePreviewTextColor.PRIMARY -> MaterialTheme.colorScheme.primary
    HomePreviewTextColor.SECONDARY -> MaterialTheme.colorScheme.secondary
    HomePreviewTextColor.TERTIARY -> MaterialTheme.colorScheme.tertiary
}

@Composable
private fun homePreviewTextColorLabel(color: HomePreviewTextColor): String = stringResource(
    when (color) {
        HomePreviewTextColor.ON_SURFACE_VARIANT -> R.string.settings_home_preview_color_muted
        HomePreviewTextColor.ON_SURFACE -> R.string.settings_home_preview_color_body
        HomePreviewTextColor.PRIMARY -> R.string.settings_home_preview_color_primary
        HomePreviewTextColor.SECONDARY -> R.string.settings_home_preview_color_secondary
        HomePreviewTextColor.TERTIARY -> R.string.settings_home_preview_color_tertiary
    }
)

@Composable
private fun HomePreviewColorSettingRow(
    selected: HomePreviewTextColor,
    onSelect: (HomePreviewTextColor) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val selectedColor = resolveHomePreviewTextColor(selected)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDialog = true }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Palette,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_home_preview_color),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = homePreviewTextColorLabel(selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(selectedColor)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.settings_home_preview_color)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HomePreviewTextColor.entries.forEach { option ->
                        val swatchColor = resolveHomePreviewTextColor(option)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelect(option)
                                    showDialog = false
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = option == selected,
                                onClick = {
                                    onSelect(option)
                                    showDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = homePreviewTextColorLabel(option),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
