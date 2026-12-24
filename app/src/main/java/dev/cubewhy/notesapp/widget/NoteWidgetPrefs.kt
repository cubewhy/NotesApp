package dev.cubewhy.notesapp.widget

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object NoteWidgetPrefs {
    private const val PREFS_NAME = "note_widget_prefs"
    private const val KEY_PREFIX = "widget_note_"

    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun setNoteId(context: Context, appWidgetId: Int, noteId: String) {
        prefs(context).edit(commit = true) { putString("$KEY_PREFIX$appWidgetId", noteId) }
        _version.update { it + 1L }
    }

    fun getNoteId(context: Context, appWidgetId: Int): String? =
        prefs(context).getString("$KEY_PREFIX$appWidgetId", null)

    fun remove(context: Context, appWidgetId: Int) {
        prefs(context).edit(commit = true) { remove("$KEY_PREFIX$appWidgetId") }
        _version.update { it + 1L }
    }
}
