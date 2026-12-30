package dev.cubewhy.notesapp.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.currentState
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.cubewhy.notesapp.MainActivity
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.data.AttachmentKind
import dev.cubewhy.notesapp.data.DaysEntry
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteDetail
import dev.cubewhy.notesapp.data.TodoItem
import dev.cubewhy.notesapp.ui.editor.EditorBlockKeys
import java.io.File
import androidx.glance.ColorFilter
import dev.cubewhy.notesapp.ui.components.DaysBadgeStyle
import dev.cubewhy.notesapp.ui.components.resolveDaysBadgePresentation

private const val MAX_BITMAP_WIDTH = 640
private const val MAX_BITMAP_HEIGHT = 480

private sealed interface WidgetContentItem {
    val key: String

    data class Days(val entry: DaysEntry) : WidgetContentItem {
        override val key: String = "days:${entry.id}"
    }

    data class Todo(val item: TodoItem) : WidgetContentItem {
        override val key: String = "todo:${item.id}"
    }

    data class ImageItem(val attachment: NoteAttachment, val file: File) : WidgetContentItem {
        override val key: String = "img:${attachment.id}"
    }

    data class AudioItem(val attachment: NoteAttachment) : WidgetContentItem {
        override val key: String = "aud:${attachment.id}"
    }

    data class Body(val text: String) : WidgetContentItem {
        override val key: String = "body"
    }
}

class NoteGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as NotesApp
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)

        provideContent {
            val prefs = currentState<Preferences>()
            val stateNoteId = prefs[NOTE_ID_KEY]
            val stateVersion = prefs[REFRESH_VERSION_KEY] ?: 0L
            val imagePage = prefs[IMAGE_PAGE_KEY] ?: 0
            val dataVersion by app.container.repository.dataVersion.collectAsState()
            val prefsVersion by NoteWidgetPrefs.version.collectAsState()

            val [noteId, note, contentItems] = remember(stateNoteId, stateVersion, dataVersion, prefsVersion) {
                val resolvedId = stateNoteId?.takeIf { it.isNotBlank() }
                    ?: NoteWidgetPrefs.getNoteId(context, appWidgetId)
                val resolvedNote = if (resolvedId != null) {
                    kotlinx.coroutines.runBlocking {
                        app.container.repository.getNoteDetail(resolvedId)?.takeIf { it.deletedAt == null }
                    }
                } else {
                    null
                }
                val resolvedItems = resolvedNote?.let { buildContentItems(app, it) } ?: emptyList()
                Triple(resolvedId, resolvedNote, resolvedItems)
            }

            val isFullscreenDays = contentItems.count { it is WidgetContentItem.Days } == 1 &&
                contentItems.none {
                    it is WidgetContentItem.Todo ||
                        it is WidgetContentItem.AudioItem ||
                        it is WidgetContentItem.Body
                }

            GlanceTheme {
                when {
                    noteId == null -> PlaceholderWidget(
                        context = context,
                        appWidgetId = appWidgetId,
                        message = context.getString(R.string.widget_tap_to_choose)
                    )

                    note == null -> PlaceholderWidget(
                        context = context,
                        appWidgetId = appWidgetId,
                        message = context.getString(R.string.widget_note_missing)
                    )

                    isFullscreenDays -> FullscreenDaysWidgetContent(
                        context = context,
                        note = note,
                        daysEntry = contentItems.filterIsInstance<WidgetContentItem.Days>().first().entry,
                        images = contentItems.filterIsInstance<WidgetContentItem.ImageItem>(),
                        currentPage = imagePage
                    )

                    else -> NoteWidgetContent(
                        context = context,
                        note = note,
                        items = contentItems
                    )
                }
            }
        }
    }

    companion object {
        val NOTE_ID_KEY = stringPreferencesKey("note_id")
        val REFRESH_VERSION_KEY = longPreferencesKey("refresh_version")
        val IMAGE_PAGE_KEY = intPreferencesKey("image_page")
    }

    private fun buildContentItems(app: NotesApp, note: NoteDetail): List<WidgetContentItem> {
        val items = mutableListOf<WidgetContentItem>()
        val orderedKeys = EditorBlockKeys.resolveOrder(note)
        val daysByKey = note.daysEntries.associateBy { EditorBlockKeys.daysKey(it.id) }

        for (key in orderedKeys) {
            if (key == EditorBlockKeys.TODO_LIST) {
                note.todoItems
                    .filter { it.text.isNotBlank() }
                    .forEach { items.add(WidgetContentItem.Todo(it)) }
            } else {
                daysByKey[key]?.let { items.add(WidgetContentItem.Days(it)) }
            }
        }

        note.attachments.forEach { attachment ->
            when (attachment.kind) {
                AttachmentKind.IMAGE -> {
                    val file = app.container.attachmentStore.fileFor(attachment)
                    items.add(WidgetContentItem.ImageItem(attachment, file))
                }

                AttachmentKind.AUDIO -> items.add(WidgetContentItem.AudioItem(attachment))
            }
        }

        val trimmedBody = note.body.trim()
        if (trimmedBody.isNotEmpty()) {
            items.add(WidgetContentItem.Body(trimmedBody))
        }
        return items
    }
}

@Composable
private fun PlaceholderWidget(
    context: Context,
    appWidgetId: Int,
    message: String
) {
    val configIntent = Intent(context, NoteWidgetConfigActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(configIntent))
    ) {
        Text(
            text = context.getString(R.string.app_name),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = message,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 13.sp
            )
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun FullscreenDaysWidgetContent(
    context: Context,
    note: NoteDetail,
    daysEntry: DaysEntry,
    images: List<WidgetContentItem.ImageItem>,
    currentPage: Int
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, note.id)
    }
    val openAction = actionStartActivity(openIntent)
    val display = DateUtils.resolveDaysDisplay(context.resources, daysEntry.targetEpochDay)
    val titleText = daysEntry.label.trim().ifBlank { note.title.trim() }

    if (images.isEmpty()) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(20.dp)
                .padding(horizontal = 14.dp, vertical = 16.dp)
                .clickable(openAction),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (titleText.isNotEmpty()) {
                Text(
                    text = titleText,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
            }
            Text(
                text = display.primaryText,
                style = TextStyle(
                    color = GlanceTheme.colors.primary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = display.secondaryText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
        }
        return
    }

    val safeIndex = ((currentPage % images.size) + images.size) % images.size
    val activeImage = images[safeIndex]
    val bitmap = decodeSampledBitmap(activeImage.file, MAX_BITMAP_WIDTH, MAX_BITMAP_HEIGHT)

    // Avoid putting clickable(openAction) on the root Box so pager button clicks are not intercepted.
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(20.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (bitmap != null) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = context.getString(R.string.note_preview_image),
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(openAction)
            )
        } else {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.surfaceVariant)
                    .clickable(openAction)
            ) {}
        }

        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.Bottom
        ) {
            if (images.size > 1) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PagerNavButton(
                        label = "‹",
                        onClick = actionRunCallback<ChangeImagePageAction>(
                            actionParametersOf(
                                ChangeImagePageAction.KEY_DELTA to -1,
                                ChangeImagePageAction.KEY_COUNT to images.size
                            )
                        )
                    )
                    Box(
                        modifier = GlanceModifier.defaultWeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${safeIndex + 1} / ${images.size}",
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = GlanceModifier
                                .background(Color(0x99000000))
                                .cornerRadius(10.dp)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    PagerNavButton(
                        label = "›",
                        onClick = actionRunCallback<ChangeImagePageAction>(
                            actionParametersOf(
                                ChangeImagePageAction.KEY_DELTA to 1,
                                ChangeImagePageAction.KEY_COUNT to images.size
                            )
                        )
                    )
                }
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(Color(0x99000000)))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clickable(openAction),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (titleText.isNotEmpty()) {
                    Text(
                        text = titleText,
                        style = TextStyle(
                            color = ColorProvider(Color(0xE6FFFFFF)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                }
                Text(
                    text = display.primaryText,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = display.secondaryText,
                    style = TextStyle(
                        color = ColorProvider(Color(0xCCFFFFFF)),
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun PagerNavButton(
    label: String,
    onClick: Action
) {
    Box(
        modifier = GlanceModifier
            .size(36.dp)
            .background(ColorProvider(Color(0x99000000)))
            .cornerRadius(18.dp)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = ColorProvider(Color.White),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun NoteWidgetContent(
    context: Context,
    note: NoteDetail,
    items: List<WidgetContentItem>
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, note.id)
    }
    val openAction = actionStartActivity(openIntent)
    val title = note.title.trim()

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(20.dp)
            .clickable(openAction)
    ) {
        LazyColumn(
            modifier = GlanceModifier.fillMaxWidth()
        ) {
            item(itemId = 1L) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(14.dp)
                        .clickable(openAction)
                ) {
                    if (title.isNotEmpty()) {
                        Text(
                            text = title,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 2
                        )
                        Spacer(modifier = GlanceModifier.height(6.dp))
                    }

                    if (items.isEmpty()) {
                        Text(
                            text = context.getString(R.string.widget_note_empty),
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        )
                    } else {
                        items.forEach { item ->
                            when (item) {
                                is WidgetContentItem.Days -> DaysWidgetRow(context, item.entry, openAction)
                                is WidgetContentItem.Todo -> TodoWidgetRow(note.id, item.item, openAction)
                                is WidgetContentItem.ImageItem -> ImageWidgetRow(context, item.file, openAction)
                                is WidgetContentItem.AudioItem -> AudioWidgetRow(context, item.attachment, openAction)
                                is WidgetContentItem.Body -> BodyWidgetRow(item.text, openAction)
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = formatMeta(context, note),
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun DaysWidgetRow(
    context: Context,
    entry: DaysEntry,
    openAction: Action
) {
    val todayColor = GlanceTheme.colors.primary.getColor(context)
    val presentation = resolveDaysBadgePresentation(context.resources, entry, todayColor)
    val accentProvider = ColorProvider(presentation.accentColor)
    val containerProvider = ColorProvider(presentation.containerColor)

    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openAction)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .background(containerProvider)
                .cornerRadius(DaysBadgeStyle.CornerRadius)
                .padding(
                    horizontal = DaysBadgeStyle.HorizontalPadding,
                    vertical = DaysBadgeStyle.VerticalPadding
                )
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_stat_days),
                contentDescription = null,
                colorFilter = ColorFilter.tint(accentProvider),
                modifier = GlanceModifier.size(DaysBadgeStyle.IconSize)
            )
            Spacer(modifier = GlanceModifier.width(DaysBadgeStyle.IconSpacing))
            Text(
                text = presentation.text,
                style = TextStyle(
                    color = accentProvider,
                    fontSize = DaysBadgeStyle.FontSize,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
    }
}

@Composable
private fun TodoWidgetRow(
    noteId: String,
    item: TodoItem,
    openAction: Action
) {
    val params = actionParametersOf(
        ToggleTodoAction.KEY_NOTE_ID to noteId,
        ToggleTodoAction.KEY_TODO_ID to item.id
    )
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openAction)) {
        CheckBox(
            checked = item.isDone,
            onCheckedChange = actionRunCallback<ToggleTodoAction>(params),
            text = item.text.trim(),
            style = TextStyle(
                color = if (item.isDone) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                fontSize = 13.sp,
                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
            ),
            maxLines = 2
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
    }
}

@Composable
private fun ImageWidgetRow(
    context: Context,
    file: File,
    openAction: Action
) {
    val bitmap = decodeSampledBitmap(file, MAX_BITMAP_WIDTH, MAX_BITMAP_HEIGHT) ?: return
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openAction)) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = context.getString(R.string.note_preview_image),
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(120.dp)
                .cornerRadius(12.dp)
        )
        Spacer(modifier = GlanceModifier.height(6.dp))
    }
}

@Composable
private fun AudioWidgetRow(
    context: Context,
    attachment: NoteAttachment,
    openAction: Action
) {
    val name = attachment.displayName.ifBlank { context.getString(R.string.audio_default_title) }
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openAction)) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.secondaryContainer)
                .cornerRadius(10.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_stat_audio),
                contentDescription = context.getString(R.string.note_preview_audio),
                modifier = GlanceModifier.size(16.dp)
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = name,
                style = TextStyle(
                    color = GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            if (attachment.durationMs > 0L) {
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = DateUtils.formatDuration(attachment.durationMs),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSecondaryContainer,
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
    }
}

@Composable
private fun BodyWidgetRow(
    text: String,
    openAction: Action
) {
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openAction)) {
        Text(
            text = text,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 13.sp
            )
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
    }
}

class ToggleTodoAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val noteId = parameters[KEY_NOTE_ID] ?: return
        val todoId = parameters[KEY_TODO_ID] ?: return
        val app = context.applicationContext as NotesApp
        app.container.repository.toggleTodoItem(noteId, todoId)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        NoteWidgetProvider.updateSingleWidget(context, appWidgetId)
    }

    companion object {
        val KEY_NOTE_ID = ActionParameters.Key<String>("note_id")
        val KEY_TODO_ID = ActionParameters.Key<String>("todo_id")
    }
}

class ChangeImagePageAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val delta = parameters[KEY_DELTA] ?: return
        val count = parameters[KEY_COUNT] ?: return
        if (count <= 1) return
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = prefs[NoteGlanceWidget.IMAGE_PAGE_KEY] ?: 0
            val next = ((current + delta) % count + count) % count
            prefs[NoteGlanceWidget.IMAGE_PAGE_KEY] = next
        }
        NoteGlanceWidget().update(context, glanceId)
    }

    companion object {
        val KEY_DELTA = ActionParameters.Key<Int>("delta")
        val KEY_COUNT = ActionParameters.Key<Int>("count")
    }
}

private fun formatMeta(context: Context, note: NoteDetail): String {
    val parts = mutableListOf<String>()
    val totalTodos = note.todoItems.count { it.text.isNotBlank() }
    if (totalTodos > 0) {
        val doneTodos = note.todoItems.count { it.text.isNotBlank() && it.isDone }
        parts.add(context.getString(R.string.note_preview_todo_progress, doneTodos, totalTodos))
    }
    parts.add(DateUtils.formatShortDate(note.createdAt))
    return parts.joinToString(" · ")
}

private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    if (!file.exists()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var inSampleSize = 1
        if (bounds.outHeight > reqHeight || bounds.outWidth > reqWidth) {
            val halfHeight = bounds.outHeight / 2
            val halfWidth = bounds.outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val options = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
    }.getOrNull()
}
