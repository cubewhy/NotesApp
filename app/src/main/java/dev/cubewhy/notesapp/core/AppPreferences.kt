package dev.cubewhy.notesapp.core

import android.content.Context
import android.content.SharedPreferences
import dev.cubewhy.notesapp.data.ViewMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class HomePreviewTextColor {
    ON_SURFACE_VARIANT,
    ON_SURFACE,
    PRIMARY,
    SECONDARY,
    TERTIARY
}

data class UserSettings(
    val viewMode: ViewMode = ViewMode.LIST,
    val pureBlackDark: Boolean = false,
    val editorFontSizeSp: Int = AppPreferences.DEFAULT_EDITOR_FONT_SIZE_SP,
    val homeFontSizeSp: Int = AppPreferences.DEFAULT_HOME_FONT_SIZE_SP,
    val previewMaxLines: Int = AppPreferences.DEFAULT_PREVIEW_MAX_LINES,
    val homePreviewTextColor: HomePreviewTextColor = HomePreviewTextColor.ON_SURFACE_VARIANT,
    val fullscreenDaysMaxHeightPx: Int = AppPreferences.DEFAULT_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
    val exportWatermark: String = AppPreferences.DEFAULT_EXPORT_WATERMARK,
    val blockScreenshots: Boolean = false,
    val appLockEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val backupDirUri: String? = null,
    val hasBackupPassword: Boolean = false,
    val lastBackupAt: Long = 0L,
    val autoCheckUpdates: Boolean = true
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun readSettings(): UserSettings {
        val viewName = prefs.getString(KEY_VIEW_MODE, ViewMode.LIST.name)
        val viewMode = runCatching { ViewMode.valueOf(viewName ?: ViewMode.LIST.name) }
            .getOrDefault(ViewMode.LIST)
        val editorFont = prefs.getInt(KEY_EDITOR_FONT_SIZE, DEFAULT_EDITOR_FONT_SIZE_SP)
            .coerceIn(MIN_EDITOR_FONT_SIZE_SP, MAX_EDITOR_FONT_SIZE_SP)
        val homeFont = prefs.getInt(KEY_HOME_FONT_SIZE, DEFAULT_HOME_FONT_SIZE_SP)
            .coerceIn(MIN_HOME_FONT_SIZE_SP, MAX_HOME_FONT_SIZE_SP)
        val previewLines = prefs.getInt(KEY_PREVIEW_MAX_LINES, DEFAULT_PREVIEW_MAX_LINES)
            .coerceIn(MIN_PREVIEW_MAX_LINES, MAX_PREVIEW_MAX_LINES)
        val previewColorName = prefs.getString(
            KEY_HOME_PREVIEW_TEXT_COLOR,
            HomePreviewTextColor.ON_SURFACE_VARIANT.name
        )
        val previewTextColor = runCatching {
            HomePreviewTextColor.valueOf(previewColorName ?: HomePreviewTextColor.ON_SURFACE_VARIANT.name)
        }.getOrDefault(HomePreviewTextColor.ON_SURFACE_VARIANT)
        val fullscreenDaysMaxHeight = prefs.getInt(
            KEY_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
            DEFAULT_FULLSCREEN_DAYS_MAX_HEIGHT_PX
        ).coerceIn(MIN_FULLSCREEN_DAYS_MAX_HEIGHT_PX, MAX_FULLSCREEN_DAYS_MAX_HEIGHT_PX)
        val exportWatermark = prefs.getString(KEY_EXPORT_WATERMARK, DEFAULT_EXPORT_WATERMARK) ?: ""
        return UserSettings(
            viewMode = viewMode,
            pureBlackDark = prefs.getBoolean(KEY_PURE_BLACK_DARK, false),
            editorFontSizeSp = editorFont,
            homeFontSizeSp = homeFont,
            previewMaxLines = previewLines,
            homePreviewTextColor = previewTextColor,
            fullscreenDaysMaxHeightPx = fullscreenDaysMaxHeight,
            exportWatermark = exportWatermark,
            blockScreenshots = prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, false),
            appLockEnabled = prefs.getBoolean(KEY_APP_LOCK, false),
            autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP, false),
            backupDirUri = prefs.getString(KEY_BACKUP_DIR_URI, null),
            hasBackupPassword = !prefs.getString(KEY_BACKUP_PASSWORD_ENC, null).isNullOrEmpty(),
            lastBackupAt = prefs.getLong(KEY_LAST_BACKUP_AT, 0L),
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        )
    }

    fun setViewMode(mode: ViewMode) {
        prefs.edit().putString(KEY_VIEW_MODE, mode.name).apply()
        _settings.update { it.copy(viewMode = mode) }
    }

    fun setPureBlackDark(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PURE_BLACK_DARK, enabled).apply()
        _settings.update { it.copy(pureBlackDark = enabled) }
    }

    fun setEditorFontSizeSp(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(MIN_EDITOR_FONT_SIZE_SP, MAX_EDITOR_FONT_SIZE_SP)
        prefs.edit().putInt(KEY_EDITOR_FONT_SIZE, clamped).apply()
        _settings.update { it.copy(editorFontSizeSp = clamped) }
    }

    fun setHomeFontSizeSp(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(MIN_HOME_FONT_SIZE_SP, MAX_HOME_FONT_SIZE_SP)
        prefs.edit().putInt(KEY_HOME_FONT_SIZE, clamped).apply()
        _settings.update { it.copy(homeFontSizeSp = clamped) }
    }

    fun setPreviewMaxLines(lines: Int) {
        val clamped = lines.coerceIn(MIN_PREVIEW_MAX_LINES, MAX_PREVIEW_MAX_LINES)
        prefs.edit().putInt(KEY_PREVIEW_MAX_LINES, clamped).apply()
        _settings.update { it.copy(previewMaxLines = clamped) }
    }

    fun setHomePreviewTextColor(color: HomePreviewTextColor) {
        prefs.edit().putString(KEY_HOME_PREVIEW_TEXT_COLOR, color.name).apply()
        _settings.update { it.copy(homePreviewTextColor = color) }
    }

    fun setFullscreenDaysMaxHeightPx(heightPx: Int) {
        val clamped = heightPx.coerceIn(
            MIN_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
            MAX_FULLSCREEN_DAYS_MAX_HEIGHT_PX
        )
        prefs.edit().putInt(KEY_FULLSCREEN_DAYS_MAX_HEIGHT_PX, clamped).apply()
        _settings.update { it.copy(fullscreenDaysMaxHeightPx = clamped) }
    }

    fun setExportWatermark(text: String) {
        val normalized = text.trim()
        prefs.edit().putString(KEY_EXPORT_WATERMARK, normalized).apply()
        _settings.update { it.copy(exportWatermark = normalized) }
    }

    fun setBlockScreenshots(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_SCREENSHOTS, enabled).apply()
        _settings.update { it.copy(blockScreenshots = enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _settings.update { it.copy(appLockEnabled = enabled) }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
        _settings.update { it.copy(autoBackupEnabled = enabled) }
    }

    fun setBackupDirUri(uri: String?) {
        prefs.edit().putString(KEY_BACKUP_DIR_URI, uri).apply()
        _settings.update { it.copy(backupDirUri = uri) }
    }

    fun setBackupPassword(plainPassword: String) {
        val enc = if (plainPassword.isEmpty()) "" else CryptoHelper.encrypt(plainPassword)
        prefs.edit().putString(KEY_BACKUP_PASSWORD_ENC, enc).apply()
        _settings.update { it.copy(hasBackupPassword = enc.isNotEmpty()) }
    }

    fun getBackupPassword(): String {
        val enc = prefs.getString(KEY_BACKUP_PASSWORD_ENC, null) ?: return ""
        return CryptoHelper.decrypt(enc)
    }

    fun setLastBackupAt(timestampMillis: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP_AT, timestampMillis).apply()
        _settings.update { it.copy(lastBackupAt = timestampMillis) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
        _settings.update { it.copy(autoCheckUpdates = enabled) }
    }

    companion object {
        const val DEFAULT_EDITOR_FONT_SIZE_SP = 16
        const val MIN_EDITOR_FONT_SIZE_SP = 12
        const val MAX_EDITOR_FONT_SIZE_SP = 28

        const val DEFAULT_HOME_FONT_SIZE_SP = 14
        const val MIN_HOME_FONT_SIZE_SP = 11
        const val MAX_HOME_FONT_SIZE_SP = 24

        const val DEFAULT_PREVIEW_MAX_LINES = 8
        const val MIN_PREVIEW_MAX_LINES = 1
        const val MAX_PREVIEW_MAX_LINES = 20

        const val DEFAULT_FULLSCREEN_DAYS_MAX_HEIGHT_PX = 1200
        const val MIN_FULLSCREEN_DAYS_MAX_HEIGHT_PX = 800
        const val MAX_FULLSCREEN_DAYS_MAX_HEIGHT_PX = 4000
        const val STEP_FULLSCREEN_DAYS_MAX_HEIGHT_PX = 100

        const val DEFAULT_EXPORT_WATERMARK = "github@cubewhy/NotesApp"

        private const val PREFS_NAME = "notes_app_prefs"
        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_PURE_BLACK_DARK = "pure_black_dark"
        private const val KEY_EDITOR_FONT_SIZE = "editor_font_size_sp"
        private const val KEY_HOME_FONT_SIZE = "home_font_size_sp"
        private const val KEY_PREVIEW_MAX_LINES = "preview_max_lines"
        private const val KEY_HOME_PREVIEW_TEXT_COLOR = "home_preview_text_color"
        private const val KEY_FULLSCREEN_DAYS_MAX_HEIGHT_PX = "fullscreen_days_max_height_px"
        private const val KEY_EXPORT_WATERMARK = "export_watermark"
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_BACKUP_DIR_URI = "backup_dir_uri"
        private const val KEY_BACKUP_PASSWORD_ENC = "backup_password_enc"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
    }
}
