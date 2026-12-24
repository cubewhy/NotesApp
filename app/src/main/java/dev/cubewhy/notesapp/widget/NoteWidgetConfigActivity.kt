package dev.cubewhy.notesapp.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.ui.components.NotePickerScreen
import dev.cubewhy.notesapp.ui.theme.NotesAppTheme
import kotlinx.coroutines.launch

class NoteWidgetConfigActivity : ComponentActivity() {
    private val container get() = (application as NotesApp).container
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val settings by container.preferences.settings.collectAsState()
            var query by remember { mutableStateOf("") }
            var daysOnly by remember { mutableStateOf(false) }
            var notes by remember { mutableStateOf<List<NoteSummary>>(emptyList()) }

            LaunchedEffect(query, daysOnly) {
                notes = container.repository.getActiveNotes(query = query, daysOnly = daysOnly)
            }

            NotesAppTheme(pureBlack = settings.pureBlackDark) {
                NotePickerScreen(
                    query = query,
                    daysOnly = daysOnly,
                    notes = notes,
                    noteFontSizeSp = settings.homeFontSizeSp,
                    previewMaxLines = settings.previewMaxLines,
                    resolveAttachmentFile = container.attachmentStore::fileFor,
                    onQueryChange = { query = it },
                    onToggleDaysOnly = { daysOnly = !daysOnly },
                    onNoteSelected = { note -> selectNote(note.id) },
                    onClose = { finish() }
                )
            }
        }
    }

    private fun selectNote(noteId: String) {
        NoteWidgetPrefs.setNoteId(this, appWidgetId, noteId)
        lifecycleScope.launch {
            try {
                NoteWidgetProvider.updateSingleWidget(this@NoteWidgetConfigActivity, appWidgetId)
            } catch (e: Exception) {
                Log.e("NoteWidgetConfig", "Failed to update widget $appWidgetId", e)
            }
            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }
}
