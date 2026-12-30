package dev.cubewhy.notesapp.ui.editor

import dev.cubewhy.notesapp.data.DaysEntry
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteDetail
import dev.cubewhy.notesapp.data.NoteReference
import dev.cubewhy.notesapp.data.NoteType
import dev.cubewhy.notesapp.data.TodoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object EditorBlockKeys {
    const val TODO_LIST = "todo"
    const val DAYS_PREFIX = "days:"

    fun daysKey(id: String): String = "$DAYS_PREFIX$id"

    fun resolveOrder(note: NoteDetail): List<String> {
        val validKeys = linkedSetOf<String>()
        note.daysEntries.forEach { validKeys.add(daysKey(it.id)) }
        if (note.todoItems.isNotEmpty()) {
            validKeys.add(TODO_LIST)
        }
        val ordered = mutableListOf<String>()
        note.blockOrder.forEach { key ->
            if (key in validKeys && key !in ordered) {
                ordered.add(key)
            }
        }
        validKeys.forEach { key ->
            if (key !in ordered) {
                ordered.add(key)
            }
        }
        return ordered
    }
}

object EditorFieldKeys {
    const val TITLE = "title"
    const val BODY = "body"
    const val TODO_PREFIX = "todo:"
    const val DAYS_PREFIX = "days:"

    fun todoKey(id: String): String = "$TODO_PREFIX$id"
    fun daysKey(id: String): String = "$DAYS_PREFIX$id"
}

data class EditorSelection(
    val start: Int,
    val end: Int
) {
    fun clamped(maxLength: Int): EditorSelection {
        val safeMax = maxLength.coerceAtLeast(0)
        return EditorSelection(
            start = start.coerceIn(0, safeMax),
            end = end.coerceIn(0, safeMax)
        )
    }
}

data class EditorCursor(
    val fieldKey: String,
    val selection: EditorSelection
)

data class EditorCursorRestoration(
    val revision: Long,
    val cursor: EditorCursor
)

data class EditorUiSnapshot(
    val note: NoteDetail,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val isDirty: Boolean,
    val cursorRestoration: EditorCursorRestoration? = null
)

/**
 * Manages note editor state and an undo/redo history stack with cursor restoration.
 * Contiguous text changes within the coalescing window merge into a single history step.
 */
class NoteEditorHistory(initial: NoteDetail) {
    private data class HistoryEntry(
        val beforeNote: NoteDetail,
        val afterNote: NoteDetail,
        val beforeCursor: EditorCursor?,
        val afterCursor: EditorCursor?
    )

    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()
    private val sessionHashes = mutableSetOf<String>()

    private var current: NoteDetail = initial.copy(blockOrder = EditorBlockKeys.resolveOrder(initial))
    private var lastTextEditAtMs: Long = 0L
    private var lastTextEditFieldKey: String? = null
    private var restorationRevision: Long = 0L
    private var cursorRestoration: EditorCursorRestoration? = null
    private var dirty: Boolean = false

    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<EditorUiSnapshot> = _state.asStateFlow()

    init {
        recordHashes(current)
    }

    val currentNote: NoteDetail
        get() = current

    val isDirty: Boolean
        get() = dirty

    fun trackedAttachmentHashes(): Set<String> = sessionHashes.toSet()

    fun updateTitle(
        title: String,
        selectionBefore: EditorSelection? = null,
        selectionAfter: EditorSelection? = null
    ) {
        if (title == current.title) return
        applyTextChange(
            fieldKey = EditorFieldKeys.TITLE,
            selectionBefore = selectionBefore,
            selectionAfter = selectionAfter
        ) { it.copy(title = title) }
    }

    fun updateBody(
        body: String,
        selectionBefore: EditorSelection? = null,
        selectionAfter: EditorSelection? = null
    ) {
        if (body == current.body) return
        applyTextChange(
            fieldKey = EditorFieldKeys.BODY,
            selectionBefore = selectionBefore,
            selectionAfter = selectionAfter
        ) { it.copy(body = body) }
    }

    fun updateTodoText(
        itemId: String,
        text: String,
        selectionBefore: EditorSelection? = null,
        selectionAfter: EditorSelection? = null
    ) {
        val existing = current.todoItems.firstOrNull { it.id == itemId } ?: return
        if (existing.text == text) return
        applyTextChange(
            fieldKey = EditorFieldKeys.todoKey(itemId),
            selectionBefore = selectionBefore,
            selectionAfter = selectionAfter
        ) { note ->
            note.copy(
                todoItems = note.todoItems.map { item ->
                    if (item.id == itemId) item.copy(text = text) else item
                }
            )
        }
    }

    fun addTodoItem(text: String = "") {
        commitAtomic { note ->
            val wasEmpty = note.todoItems.isEmpty()
            val nextTodos = note.todoItems + TodoItem(text = text, position = note.todoItems.size)
            val nextOrder = if (wasEmpty) {
                EditorBlockKeys.resolveOrder(note) + EditorBlockKeys.TODO_LIST
            } else {
                EditorBlockKeys.resolveOrder(note)
            }
            note.copy(
                type = if (note.type == NoteType.NOTE) NoteType.TODO else note.type,
                todoItems = nextTodos,
                blockOrder = nextOrder.distinct()
            )
        }
    }

    fun toggleTodoItem(itemId: String) {
        commitAtomic { note ->
            note.copy(
                todoItems = note.todoItems.map { item ->
                    if (item.id == itemId) item.copy(isDone = !item.isDone) else item
                }
            )
        }
    }

    fun removeTodoItem(itemId: String) {
        commitAtomic { note ->
            val remaining = note.todoItems
                .filterNot { it.id == itemId }
                .mapIndexed { idx, item -> item.copy(position = idx) }
            val nextOrder = if (remaining.isEmpty()) {
                EditorBlockKeys.resolveOrder(note).filterNot { it == EditorBlockKeys.TODO_LIST }
            } else {
                EditorBlockKeys.resolveOrder(note)
            }
            note.copy(todoItems = remaining, blockOrder = nextOrder)
        }
    }

    fun moveTodoItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        commitAtomic { note ->
            if (fromIndex !in note.todoItems.indices || toIndex !in note.todoItems.indices) return@commitAtomic note
            val mutable = note.todoItems.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            note.copy(todoItems = mutable.mapIndexed { idx, item -> item.copy(position = idx) })
        }
    }

    fun addDaysEntry(entry: DaysEntry) {
        commitAtomic { note ->
            val nextEntries = note.daysEntries + entry.copy(position = note.daysEntries.size)
            val nextOrder = EditorBlockKeys.resolveOrder(note) + EditorBlockKeys.daysKey(entry.id)
            note.copy(
                type = if (note.type == NoteType.NOTE && note.todoItems.isEmpty()) NoteType.DAYS else note.type,
                daysEntries = nextEntries,
                blockOrder = nextOrder.distinct()
            )
        }
    }

    fun updateDaysEntry(
        entry: DaysEntry,
        selectionBefore: EditorSelection? = null,
        selectionAfter: EditorSelection? = null
    ) {
        val existing = current.daysEntries.firstOrNull { it.id == entry.id } ?: return
        if (existing == entry) return
        val isLabelEditOnly = existing.copy(label = entry.label) == entry
        if (isLabelEditOnly) {
            applyTextChange(
                fieldKey = EditorFieldKeys.daysKey(entry.id),
                selectionBefore = selectionBefore,
                selectionAfter = selectionAfter
            ) { note ->
                note.copy(
                    daysEntries = note.daysEntries.map {
                        if (it.id == entry.id) entry else it
                    }
                )
            }
        } else {
            commitAtomic { note ->
                note.copy(
                    daysEntries = note.daysEntries.map {
                        if (it.id == entry.id) entry else it
                    }
                )
            }
        }
    }

    fun removeDaysEntry(entryId: String) {
        commitAtomic { note ->
            val remaining = note.daysEntries
                .filterNot { it.id == entryId }
                .mapIndexed { idx, item -> item.copy(position = idx) }
            val nextOrder = EditorBlockKeys.resolveOrder(note)
                .filterNot { it == EditorBlockKeys.daysKey(entryId) }
            note.copy(daysEntries = remaining, blockOrder = nextOrder)
        }
    }

    fun moveBlock(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        commitAtomic { note ->
            val order = EditorBlockKeys.resolveOrder(note).toMutableList()
            if (fromIndex !in order.indices || toIndex !in order.indices) return@commitAtomic note
            val moved = order.removeAt(fromIndex)
            order.add(toIndex, moved)

            val daysByKey = note.daysEntries.associateBy { EditorBlockKeys.daysKey(it.id) }
            val reorderedDays = order
                .mapNotNull { daysByKey[it] }
                .mapIndexed { idx, item -> item.copy(position = idx) }

            note.copy(
                daysEntries = reorderedDays,
                blockOrder = order
            )
        }
    }

    fun addAttachment(attachment: NoteAttachment) {
        sessionHashes.add(attachment.sha256)
        commitAtomic { note ->
            note.copy(
                attachments = note.attachments + attachment.copy(position = note.attachments.size)
            )
        }
    }

    fun removeAttachment(attachmentId: String) {
        commitAtomic { note ->
            note.copy(
                attachments = note.attachments
                    .filterNot { it.id == attachmentId }
                    .mapIndexed { idx, item -> item.copy(position = idx) }
            )
        }
    }

    fun renameAttachment(attachmentId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        commitAtomic { note ->
            val current = note.attachments.firstOrNull { it.id == attachmentId } ?: return@commitAtomic note
            if (current.displayName == trimmed) return@commitAtomic note
            note.copy(
                attachments = note.attachments.map { item ->
                    if (item.id == attachmentId) item.copy(displayName = trimmed) else item
                }
            )
        }
    }

    fun moveAttachment(fromId: String, toId: String) {
        if (fromId == toId) return
        commitAtomic { note ->
            val list = note.attachments.toMutableList()
            val fromIndex = list.indexOfFirst { it.id == fromId }
            val toIndex = list.indexOfFirst { it.id == toId }
            if (fromIndex < 0 || toIndex < 0) return@commitAtomic note
            val moved = list.removeAt(fromIndex)
            list.add(toIndex, moved)
            note.copy(
                attachments = list.mapIndexed { idx, item -> item.copy(position = idx) }
            )
        }
    }

    fun addReference(reference: NoteReference) {
        commitAtomic { note ->
            if (note.references.any { it.targetNoteId == reference.targetNoteId }) {
                return@commitAtomic note
            }
            note.copy(
                references = note.references + reference.copy(position = note.references.size)
            )
        }
    }

    fun removeReference(referenceId: String) {
        commitAtomic { note ->
            note.copy(
                references = note.references
                    .filterNot { it.id == referenceId }
                    .mapIndexed { idx, item -> item.copy(position = idx) }
            )
        }
    }

    fun moveReference(fromId: String, toId: String) {
        if (fromId == toId) return
        commitAtomic { note ->
            val list = note.references.toMutableList()
            val fromIndex = list.indexOfFirst { it.id == fromId }
            val toIndex = list.indexOfFirst { it.id == toId }
            if (fromIndex < 0 || toIndex < 0) return@commitAtomic note
            val moved = list.removeAt(fromIndex)
            list.add(toIndex, moved)
            note.copy(
                references = list.mapIndexed { idx, item -> item.copy(position = idx) }
            )
        }
    }

    fun togglePinned() {
        commitAtomic { note -> note.copy(isPinned = !note.isPinned) }
    }

    fun undo(): Boolean {
        val entry = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(entry)
        current = entry.beforeNote
        lastTextEditFieldKey = null
        lastTextEditAtMs = 0L
        cursorRestoration = entry.beforeCursor?.let {
            EditorCursorRestoration(revision = ++restorationRevision, cursor = it)
        }
        dirty = true
        emit()
        return true
    }

    fun redo(): Boolean {
        val entry = redoStack.removeLastOrNull() ?: return false
        pushUndo(entry)
        current = entry.afterNote
        lastTextEditFieldKey = null
        lastTextEditAtMs = 0L
        cursorRestoration = entry.afterCursor?.let {
            EditorCursorRestoration(revision = ++restorationRevision, cursor = it)
        }
        dirty = true
        emit()
        return true
    }

    fun markSaved(updatedAt: Long? = null) {
        if (updatedAt != null) {
            current = current.copy(updatedAt = updatedAt)
        }
        dirty = false
        emit()
    }

    fun syncExternalTodoStates(latestTodoItems: List<TodoItem>, updatedAt: Long) {
        if (dirty) return
        val latestById = latestTodoItems.associateBy { it.id }
        var changed = false
        val synced = current.todoItems.map { item ->
            val remote = latestById[item.id]
            if (remote != null && remote.isDone != item.isDone) {
                changed = true
                item.copy(isDone = remote.isDone)
            } else {
                item
            }
        }
        if (changed) {
            current = current.copy(todoItems = synced, updatedAt = updatedAt)
            emit()
        }
    }

    private fun applyTextChange(
        fieldKey: String,
        selectionBefore: EditorSelection?,
        selectionAfter: EditorSelection?,
        transform: (NoteDetail) -> NoteDetail
    ) {
        val next = transform(current)
        if (next == current) return

        val now = System.currentTimeMillis()
        val beforeCursor = selectionBefore?.let { EditorCursor(fieldKey, it) }
        val afterCursor = selectionAfter?.let { EditorCursor(fieldKey, it) }

        val lastEntry = undoStack.lastOrNull()
        val isCursorContiguous = lastEntry?.afterCursor == null ||
                beforeCursor == null ||
                lastEntry.afterCursor == beforeCursor
        val shouldCoalesce = lastTextEditFieldKey == fieldKey &&
                (now - lastTextEditAtMs) < TEXT_COALESCE_WINDOW_MS &&
                lastEntry != null &&
                isCursorContiguous

        if (shouldCoalesce) {
            undoStack[undoStack.lastIndex] = lastEntry.copy(
                afterNote = next,
                afterCursor = afterCursor
            )
        } else {
            pushUndo(
                HistoryEntry(
                    beforeNote = current,
                    afterNote = next,
                    beforeCursor = beforeCursor,
                    afterCursor = afterCursor
                )
            )
        }

        redoStack.clear()
        current = next
        lastTextEditFieldKey = fieldKey
        lastTextEditAtMs = now
        cursorRestoration = null
        dirty = true
        emit()
    }

    private fun commitAtomic(transform: (NoteDetail) -> NoteDetail) {
        val next = transform(current)
        if (next == current) return
        pushUndo(
            HistoryEntry(
                beforeNote = current,
                afterNote = next,
                beforeCursor = null,
                afterCursor = null
            )
        )
        redoStack.clear()
        current = next
        recordHashes(next)
        lastTextEditFieldKey = null
        lastTextEditAtMs = 0L
        cursorRestoration = null
        dirty = true
        emit()
    }

    private fun pushUndo(entry: HistoryEntry) {
        undoStack.addLast(entry)
        while (undoStack.size > MAX_HISTORY_SIZE) {
            undoStack.removeFirst()
        }
    }

    private fun recordHashes(note: NoteDetail) {
        note.attachments.forEach { sessionHashes.add(it.sha256) }
    }

    private fun emit() {
        _state.value = snapshot()
    }

    private fun snapshot(): EditorUiSnapshot = EditorUiSnapshot(
        note = current,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        isDirty = dirty,
        cursorRestoration = cursorRestoration
    )

    private companion object {
        const val TEXT_COALESCE_WINDOW_MS = 650L
        const val MAX_HISTORY_SIZE = 100
    }
}