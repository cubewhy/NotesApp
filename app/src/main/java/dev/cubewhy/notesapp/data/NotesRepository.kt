package dev.cubewhy.notesapp.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.UUID

class NotesRepository(
    private val dbHelper: NotesDbHelper,
    private val attachmentStore: AttachmentStore
) {
    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

    fun notifyChanged() {
        _dataVersion.update { it + 1L }
    }

    suspend fun getActiveNotes(query: String = "", daysOnly: Boolean = false): List<NoteSummary> =
        withContext(Dispatchers.IO) {
            querySummaries(inTrash = false, query = query, daysOnly = daysOnly)
        }

    suspend fun getTrashNotes(): List<NoteSummary> =
        withContext(Dispatchers.IO) {
            querySummaries(inTrash = true, query = "", daysOnly = false)
        }

    private fun querySummaries(
        inTrash: Boolean,
        query: String,
        daysOnly: Boolean
    ): List<NoteSummary> {
        val trimmed = query.trim()
        val notes = mutableListOf<NoteSummary>()
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.readableDatabase
            val whereParts = mutableListOf<String>()
            val args = mutableListOf<String>()

            if (inTrash) {
                whereParts.add("n.deleted_at IS NOT NULL")
            } else {
                whereParts.add("n.deleted_at IS NULL")
            }

            if (daysOnly) {
                whereParts.add("(n.type = 'DAYS' OR EXISTS (SELECT 1 FROM days_entries d WHERE d.note_id = n.id))")
            }

            if (trimmed.isNotEmpty()) {
                val pattern = "%$trimmed%"
                whereParts.add(
                    """
                    (n.title LIKE ? OR n.body LIKE ?
                     OR EXISTS (SELECT 1 FROM todo_items t WHERE t.note_id = n.id AND t.content LIKE ?)
                     OR EXISTS (SELECT 1 FROM days_entries d WHERE d.note_id = n.id AND d.label LIKE ?)
                     OR EXISTS (SELECT 1 FROM note_attachments na WHERE na.note_id = n.id AND na.display_name LIKE ?))
                    """.trimIndent()
                )
                repeat(5) { args.add(pattern) }
            }

            val orderBy = if (inTrash) {
                "n.deleted_at DESC"
            } else {
                "n.is_pinned DESC, n.created_at DESC"
            }

            val sql = """
                SELECT n.id, n.title, n.body, n.type, n.is_pinned, n.created_at, n.updated_at, n.deleted_at, n.block_order
                FROM notes n
                WHERE ${whereParts.joinToString(" AND ")}
                ORDER BY $orderBy
            """.trimIndent()

            val rows = mutableListOf<NoteRow>()
            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    rows.add(cursor.toNoteRow())
                }
            }

            if (rows.isEmpty()) return emptyList()

            val ids = rows.map { it.id }
            val todoCounts = loadTodoCounts(db, ids)
            val daysMap = loadDaysEntries(db, ids)
            val attachMap = loadAttachmentSummaries(db, ids)
            val referencesMap = loadNoteReferences(db, ids)

            for (row in rows) {
                val (todoTotal, todoDone) = todoCounts[row.id] ?: (0 to 0)
                val daysList = daysMap[row.id].orEmpty()
                val attach = attachMap[row.id]
                val bodyPreview = buildPreview(db, row)
                notes.add(
                    NoteSummary(
                        id = row.id,
                        title = row.title,
                        bodyPreview = bodyPreview,
                        type = row.type,
                        isPinned = row.isPinned,
                        createdAt = row.createdAt,
                        updatedAt = row.updatedAt,
                        deletedAt = row.deletedAt,
                        todoTotal = todoTotal,
                        todoDone = todoDone,
                        daysEntries = daysList,
                        firstImageAttachment = attach?.firstImage,
                        imageCount = attach?.imageCount ?: 0,
                        audioCount = attach?.audioCount ?: 0,
                        references = referencesMap[row.id].orEmpty()
                    )
                )
            }
        }
        return notes
    }

    private fun buildPreview(db: SQLiteDatabase, row: NoteRow): String {
        val cleanBody = row.body
            .replace("\r\n", "\n")
            .trim()
        if (cleanBody.isNotEmpty()) {
            return cleanBody.lineSequence().take(24).joinToString("\n").take(1600)
        }
        db.rawQuery(
            "SELECT content, is_done FROM todo_items WHERE note_id = ? AND content != '' ORDER BY position LIMIT 20",
            arrayOf(row.id)
        ).use { c ->
            val items = mutableListOf<String>()
            while (c.moveToNext()) {
                val mark = if (c.getInt(1) == 1) "☑" else "☐"
                items.add("$mark ${c.getString(0).trim()}")
            }
            if (items.isNotEmpty()) return items.joinToString("\n")
        }
        return ""
    }

    private fun loadTodoCounts(db: SQLiteDatabase, ids: List<String>): Map<String, Pair<Int, Int>> {
        val map = mutableMapOf<String, Pair<Int, Int>>()
        val placeholders = ids.joinToString(",") { "?" }
        val sql = """
            SELECT note_id, COUNT(*), SUM(CASE WHEN is_done = 1 THEN 1 ELSE 0 END)
            FROM todo_items
            WHERE note_id IN ($placeholders) AND content != ''
            GROUP BY note_id
        """.trimIndent()
        db.rawQuery(sql, ids.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getInt(1) to c.getInt(2)
            }
        }
        return map
    }

    private fun loadDaysEntries(
        db: SQLiteDatabase,
        ids: List<String>
    ): Map<String, List<DaysEntry>> {
        val map = mutableMapOf<String, MutableList<DaysEntry>>()
        val placeholders = ids.joinToString(",") { "?" }
        val sql = """
            SELECT id, note_id, label, target_epoch_day, mode, notify_enabled, notify_hour, notify_minute, position
            FROM days_entries
            WHERE note_id IN ($placeholders)
            ORDER BY position ASC
        """.trimIndent()
        db.rawQuery(sql, ids.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val noteId = c.getString(1)
                val entry = DaysEntry(
                    id = c.getString(0),
                    label = c.getString(2),
                    targetEpochDay = c.getLong(3),
                    mode = runCatching { DaysMode.valueOf(c.getString(4)) }.getOrDefault(DaysMode.AUTO),
                    notifyEnabled = c.getInt(5) == 1,
                    notifyHour = c.getInt(6),
                    notifyMinute = c.getInt(7),
                    position = c.getInt(8)
                )
                map.getOrPut(noteId) { mutableListOf() }.add(entry)
            }
        }
        return map
    }

    private data class AttachmentSummary(
        val firstImage: NoteAttachment?,
        val imageCount: Int,
        val audioCount: Int
    )

    private fun loadAttachmentSummaries(
        db: SQLiteDatabase,
        ids: List<String>
    ): Map<String, AttachmentSummary> {
        val counts = mutableMapOf<String, Triple<NoteAttachment?, Int, Int>>()
        val placeholders = ids.joinToString(",") { "?" }
        val sql = """
            SELECT na.id, na.note_id, na.sha256, na.kind, na.display_name, na.position,
                   a.extension, a.mime_type, a.size_bytes, a.duration_ms
            FROM note_attachments na
            INNER JOIN attachments a ON a.sha256 = na.sha256
            WHERE na.note_id IN ($placeholders)
            ORDER BY na.position ASC
        """.trimIndent()
        db.rawQuery(sql, ids.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val noteId = c.getString(1)
                val kind = runCatching { AttachmentKind.valueOf(c.getString(3)) }
                    .getOrDefault(AttachmentKind.IMAGE)
                val prev = counts[noteId] ?: Triple(null, 0, 0)
                if (kind == AttachmentKind.IMAGE) {
                    val img = prev.first ?: NoteAttachment(
                        id = c.getString(0),
                        sha256 = c.getString(2),
                        kind = kind,
                        displayName = c.getString(4),
                        position = c.getInt(5),
                        extension = c.getString(6),
                        mimeType = c.getString(7),
                        sizeBytes = c.getLong(8),
                        durationMs = c.getLong(9)
                    )
                    counts[noteId] = Triple(img, prev.second + 1, prev.third)
                } else {
                    counts[noteId] = Triple(prev.first, prev.second, prev.third + 1)
                }
            }
        }
        return counts.mapValues { (_, t) -> AttachmentSummary(t.first, t.second, t.third) }
    }

    private fun loadNoteReferences(
        db: SQLiteDatabase,
        ids: List<String>
    ): Map<String, List<NoteReference>> {
        val map = mutableMapOf<String, MutableList<NoteReference>>()
        val placeholders = ids.joinToString(",") { "?" }
        val sql = """
            SELECT nr.id, nr.note_id, nr.target_note_id, nr.position, tn.id, tn.title, tn.body, tn.deleted_at
            FROM note_references nr
            LEFT JOIN notes tn ON tn.id = nr.target_note_id
            WHERE nr.note_id IN ($placeholders)
            ORDER BY nr.position ASC
        """.trimIndent()
        db.rawQuery(sql, ids.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val noteId = c.getString(1)
                val isMissing = c.isNull(4)
                val targetBody = if (isMissing) "" else c.getString(6).replace("\r\n", "\n").trim()
                val ref = NoteReference(
                    id = c.getString(0),
                    targetNoteId = c.getString(2),
                    position = c.getInt(3),
                    targetTitle = if (isMissing) "" else c.getString(5),
                    targetPreview = targetBody.lineSequence().take(5).joinToString("\n").take(400),
                    isTargetMissing = isMissing,
                    isTargetInTrash = !isMissing && !c.isNull(7)
                )
                map.getOrPut(noteId) { mutableListOf() }.add(ref)
            }
        }
        return map
    }

    suspend fun getNoteDetail(noteId: String): NoteDetail? = withContext(Dispatchers.IO) {
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.readableDatabase
            val row = db.rawQuery(
                "SELECT id, title, body, type, is_pinned, created_at, updated_at, deleted_at, block_order FROM notes WHERE id = ?",
                arrayOf(noteId)
            ).use { c ->
                if (c.moveToFirst()) c.toNoteRow() else null
            } ?: return@withContext null

            val todos = mutableListOf<TodoItem>()
            db.rawQuery(
                "SELECT id, content, is_done, position FROM todo_items WHERE note_id = ? ORDER BY position ASC",
                arrayOf(noteId)
            ).use { c ->
                while (c.moveToNext()) {
                    todos.add(
                        TodoItem(
                            id = c.getString(0),
                            text = c.getString(1),
                            isDone = c.getInt(2) == 1,
                            position = c.getInt(3)
                        )
                    )
                }
            }

            val days = mutableListOf<DaysEntry>()
            db.rawQuery(
                """
                SELECT id, label, target_epoch_day, mode, notify_enabled, notify_hour, notify_minute, position
                FROM days_entries WHERE note_id = ? ORDER BY position ASC
                """.trimIndent(),
                arrayOf(noteId)
            ).use { c ->
                while (c.moveToNext()) {
                    days.add(
                        DaysEntry(
                            id = c.getString(0),
                            label = c.getString(1),
                            targetEpochDay = c.getLong(2),
                            mode = runCatching { DaysMode.valueOf(c.getString(3)) }.getOrDefault(DaysMode.AUTO),
                            notifyEnabled = c.getInt(4) == 1,
                            notifyHour = c.getInt(5),
                            notifyMinute = c.getInt(6),
                            position = c.getInt(7)
                        )
                    )
                }
            }

            val attachments = mutableListOf<NoteAttachment>()
            db.rawQuery(
                """
                SELECT na.id, na.sha256, na.kind, na.display_name, na.position,
                       a.extension, a.mime_type, a.size_bytes, a.duration_ms
                FROM note_attachments na
                INNER JOIN attachments a ON a.sha256 = na.sha256
                WHERE na.note_id = ?
                ORDER BY na.position ASC
                """.trimIndent(),
                arrayOf(noteId)
            ).use { c ->
                while (c.moveToNext()) {
                    attachments.add(
                        NoteAttachment(
                            id = c.getString(0),
                            sha256 = c.getString(1),
                            kind = runCatching { AttachmentKind.valueOf(c.getString(2)) }
                                .getOrDefault(AttachmentKind.IMAGE),
                            displayName = c.getString(3),
                            position = c.getInt(4),
                            extension = c.getString(5),
                            mimeType = c.getString(6),
                            sizeBytes = c.getLong(7),
                            durationMs = c.getLong(8)
                        )
                    )
                }
            }

            val references = mutableListOf<NoteReference>()
            db.rawQuery(
                """
                SELECT nr.id, nr.target_note_id, nr.position, tn.id, tn.title, tn.body, tn.deleted_at
                FROM note_references nr
                LEFT JOIN notes tn ON tn.id = nr.target_note_id
                WHERE nr.note_id = ?
                ORDER BY nr.position ASC
                """.trimIndent(),
                arrayOf(noteId)
            ).use { c ->
                while (c.moveToNext()) {
                    val isMissing = c.isNull(3)
                    val targetBody = if (isMissing) "" else c.getString(5).replace("\r\n", "\n").trim()
                    references.add(
                        NoteReference(
                            id = c.getString(0),
                            targetNoteId = c.getString(1),
                            position = c.getInt(2),
                            targetTitle = if (isMissing) "" else c.getString(4),
                            targetPreview = targetBody.lineSequence().take(24).joinToString("\n").take(1600),
                            isTargetMissing = isMissing,
                            isTargetInTrash = !isMissing && !c.isNull(6)
                        )
                    )
                }
            }

            NoteDetail(
                id = row.id,
                title = row.title,
                body = row.body,
                type = row.type,
                isPinned = row.isPinned,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
                deletedAt = row.deletedAt,
                todoItems = todos,
                daysEntries = days,
                attachments = attachments,
                references = references,
                blockOrder = parseBlockOrder(row.blockOrder)
            )
        }
    }

    suspend fun saveNote(
        detail: NoteDetail,
        runGc: Boolean = false,
        touchUpdatedAt: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val effectiveUpdatedAt = if (touchUpdatedAt) now else detail.updatedAt
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val noteValues = ContentValues().apply {
                    put("id", detail.id)
                    put("title", detail.title)
                    put("body", detail.body)
                    put("type", detail.type.name)
                    put("is_pinned", if (detail.isPinned) 1 else 0)
                    put("created_at", detail.createdAt)
                    put("updated_at", effectiveUpdatedAt)
                    if (detail.deletedAt == null) putNull("deleted_at") else put("deleted_at", detail.deletedAt)
                    put("block_order", detail.blockOrder.joinToString(","))
                }
                db.insertWithOnConflict("notes", null, noteValues, SQLiteDatabase.CONFLICT_REPLACE)

                db.delete("todo_items", "note_id = ?", arrayOf(detail.id))
                detail.todoItems.forEachIndexed { idx, item ->
                    val cv = ContentValues().apply {
                        put("id", item.id.ifBlank { UUID.randomUUID().toString() })
                        put("note_id", detail.id)
                        put("content", item.text)
                        put("is_done", if (item.isDone) 1 else 0)
                        put("position", idx)
                    }
                    db.insert("todo_items", null, cv)
                }

                db.delete("days_entries", "note_id = ?", arrayOf(detail.id))
                detail.daysEntries.forEachIndexed { idx, entry ->
                    val cv = ContentValues().apply {
                        put("id", entry.id.ifBlank { UUID.randomUUID().toString() })
                        put("note_id", detail.id)
                        put("label", entry.label)
                        put("target_epoch_day", entry.targetEpochDay)
                        put("mode", entry.mode.name)
                        put("notify_enabled", if (entry.notifyEnabled) 1 else 0)
                        put("notify_hour", entry.notifyHour)
                        put("notify_minute", entry.notifyMinute)
                        put("position", idx)
                    }
                    db.insert("days_entries", null, cv)
                }

                db.delete("note_attachments", "note_id = ?", arrayOf(detail.id))
                detail.attachments.forEachIndexed { idx, attachment ->
                    val stored = ContentValues().apply {
                        put("sha256", attachment.sha256)
                        put("extension", attachment.extension)
                        put("mime_type", attachment.mimeType)
                        put("size_bytes", attachment.sizeBytes)
                        put("duration_ms", attachment.durationMs)
                        put("created_at", now)
                    }
                    db.insertWithOnConflict(
                        "attachments",
                        null,
                        stored,
                        SQLiteDatabase.CONFLICT_IGNORE
                    )
                    val link = ContentValues().apply {
                        put("id", attachment.id.ifBlank { UUID.randomUUID().toString() })
                        put("note_id", detail.id)
                        put("sha256", attachment.sha256)
                        put("kind", attachment.kind.name)
                        put("display_name", attachment.displayName)
                        put("position", idx)
                    }
                    db.insert("note_attachments", null, link)
                }

                db.delete("note_references", "note_id = ?", arrayOf(detail.id))
                detail.references.forEachIndexed { idx, ref ->
                    val link = ContentValues().apply {
                        put("id", ref.id.ifBlank { UUID.randomUUID().toString() })
                        put("note_id", detail.id)
                        put("target_note_id", ref.targetNoteId)
                        put("position", idx)
                    }
                    db.insert("note_references", null, link)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        if (runGc) {
            attachmentStore.collectGarbage()
        }
        notifyChanged()
        effectiveUpdatedAt
    }

    suspend fun toggleTodoItem(noteId: String, todoId: String): Boolean = withContext(Dispatchers.IO) {
        val updated = synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val currentDone = db.rawQuery(
                "SELECT is_done FROM todo_items WHERE note_id = ? AND id = ?",
                arrayOf(noteId, todoId)
            ).use { c ->
                if (c.moveToFirst()) c.getInt(0) == 1 else null
            } ?: return@synchronized false

            val nextDone = if (currentDone) 0 else 1
            val values = ContentValues().apply { put("is_done", nextDone) }
            val rows = db.update(
                "todo_items",
                values,
                "note_id = ? AND id = ?",
                arrayOf(noteId, todoId)
            )
            if (rows > 0) {
                val noteValues = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
                db.update("notes", noteValues, "id = ?", arrayOf(noteId))
            }
            rows > 0
        }
        if (updated) {
            notifyChanged()
        }
        updated
    }

    suspend fun setPinned(noteIds: Collection<String>, pinned: Boolean) = withContext(Dispatchers.IO) {
        if (noteIds.isEmpty()) return@withContext
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val placeholders = noteIds.joinToString(",") { "?" }
            val cv = ContentValues().apply { put("is_pinned", if (pinned) 1 else 0) }
            db.update("notes", cv, "id IN ($placeholders)", noteIds.toTypedArray())
        }
        notifyChanged()
    }

    suspend fun moveToTrash(noteIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (noteIds.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val placeholders = noteIds.joinToString(",") { "?" }
            val cv = ContentValues().apply {
                put("deleted_at", now)
                put("is_pinned", 0)
            }
            db.update("notes", cv, "id IN ($placeholders)", noteIds.toTypedArray())
        }
        notifyChanged()
    }

    suspend fun restoreFromTrash(noteIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (noteIds.isEmpty()) return@withContext
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val placeholders = noteIds.joinToString(",") { "?" }
            val cv = ContentValues().apply { putNull("deleted_at") }
            db.update("notes", cv, "id IN ($placeholders)", noteIds.toTypedArray())
        }
        notifyChanged()
    }

    suspend fun deletePermanently(noteIds: Collection<String>): Int = withContext(Dispatchers.IO) {
        if (noteIds.isEmpty()) return@withContext 0
        val deleted: Int
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val placeholders = noteIds.joinToString(",") { "?" }
            deleted = db.delete("notes", "id IN ($placeholders)", noteIds.toTypedArray())
        }
        attachmentStore.collectGarbage()
        notifyChanged()
        deleted
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val deleted: Int
        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            deleted = db.delete("notes", "deleted_at IS NOT NULL", null)
        }
        attachmentStore.collectGarbage()
        notifyChanged()
        deleted
    }

    suspend fun getAllActiveDaysReminders(): List<DaysReminderTarget> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<DaysReminderTarget>()
            synchronized(dbHelper.dbLock) {
                val db = dbHelper.readableDatabase
                val sql = """
                    SELECT d.id, d.note_id, d.label, d.target_epoch_day, d.notify_hour, d.notify_minute, n.title
                    FROM days_entries d
                    INNER JOIN notes n ON n.id = d.note_id
                    WHERE n.deleted_at IS NULL AND d.notify_enabled = 1
                """.trimIndent()
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val entryLabel = c.getString(2).ifBlank { c.getString(6) }
                        result.add(
                            DaysReminderTarget(
                                entryId = c.getString(0),
                                noteId = c.getString(1),
                                label = entryLabel,
                                targetEpochDay = c.getLong(3),
                                notifyHour = c.getInt(4),
                                notifyMinute = c.getInt(5)
                            )
                        )
                    }
                }
            }
            result
        }

    suspend fun formatNotesForClipboard(noteIds: Collection<String>): String =
        withContext(Dispatchers.IO) {
            noteIds.mapNotNull { getNoteDetail(it) }
                .joinToString("\n\n---\n\n") { formatNoteAsPlainText(it) }
        }

    fun formatNoteAsPlainText(detail: NoteDetail): String = buildString {
        if (detail.title.isNotBlank()) {
            append(detail.title.trim())
        }
        if (detail.body.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(detail.body.trim())
        }
        if (detail.todoItems.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            detail.todoItems.filter { it.text.isNotBlank() }.forEachIndexed { idx, item ->
                if (idx > 0) append('\n')
                append(if (item.isDone) "[x] " else "[ ] ")
                append(item.text.trim())
            }
        }
        if (detail.daysEntries.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            detail.daysEntries.forEachIndexed { idx, entry ->
                if (idx > 0) append('\n')
                if (entry.label.isNotBlank()) {
                    append(entry.label.trim()).append(": ")
                }
                append(dev.cubewhy.notesapp.core.DateUtils.formatEpochDay(entry.targetEpochDay))
            }
        }
    }

    private fun parseBlockOrder(raw: String): List<String> =
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private data class NoteRow(
        val id: String,
        val title: String,
        val body: String,
        val type: NoteType,
        val isPinned: Boolean,
        val createdAt: Long,
        val updatedAt: Long,
        val deletedAt: Long?,
        val blockOrder: String
    )

    private fun Cursor.toNoteRow(): NoteRow = NoteRow(
        id = getString(0),
        title = getString(1),
        body = getString(2),
        type = runCatching { NoteType.valueOf(getString(3)) }.getOrDefault(NoteType.NOTE),
        isPinned = getInt(4) == 1,
        createdAt = getLong(5),
        updatedAt = getLong(6),
        deletedAt = if (isNull(7)) null else getLong(7),
        blockOrder = if (columnCount > 8 && !isNull(8)) getString(8) else ""
    )
}
