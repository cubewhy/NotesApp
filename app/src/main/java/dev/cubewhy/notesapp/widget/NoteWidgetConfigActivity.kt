package dev.cubewhy.notesapp.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.ui.components.NoteSummaryCard
import dev.cubewhy.notesapp.ui.theme.NotesAppTheme
import kotlinx.coroutines.launch
import java.io.File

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
                WidgetNotePickerScreen(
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

@Composable
private fun WidgetNotePickerScreen(
    query: String,
    daysOnly: Boolean,
    notes: List<NoteSummary>,
    noteFontSizeSp: Int,
    previewMaxLines: Int,
    resolveAttachmentFile: (NoteAttachment) -> File,
    onQueryChange: (String) -> Unit,
    onToggleDaysOnly: () -> Unit,
    onNoteSelected: (NoteSummary) -> Unit,
    onClose: () -> Unit
) {
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_close)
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

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = daysOnly,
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

            if (notes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.widget_config_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteSummaryCard(
                            note = note,
                            isSelected = false,
                            isSelectionMode = false,
                            isGrid = false,
                            resolveAttachmentFile = resolveAttachmentFile,
                            onClick = { onNoteSelected(note) },
                            noteFontSizeSp = noteFontSizeSp,
                            previewMaxLines = previewMaxLines
                        )
                    }
                }
            }
        }
    }
}
