package dev.cubewhy.notesapp.data

import java.util.UUID

enum class NoteType {
    NOTE,
    TODO,
    DAYS
}

enum class DaysMode {
    AUTO,
    COUNTDOWN,
    COUNTUP
}

enum class ViewMode {
    LIST,
    GRID
}

enum class AttachmentKind {
    IMAGE,
    AUDIO
}

data class TodoItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val isDone: Boolean = false,
    val position: Int = 0
)

data class DaysEntry(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val targetEpochDay: Long,
    val mode: DaysMode = DaysMode.AUTO,
    val notifyEnabled: Boolean = false,
    val notifyHour: Int = 9,
    val notifyMinute: Int = 0,
    val position: Int = 0
)

data class NoteAttachment(
    val id: String = UUID.randomUUID().toString(),
    val sha256: String,
    val kind: AttachmentKind,
    val displayName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val position: Int = 0
)

data class NoteReference(
    val id: String = UUID.randomUUID().toString(),
    val targetNoteId: String,
    val targetTitle: String = "",
    val targetPreview: String = "",
    val isTargetMissing: Boolean = false,
    val isTargetInTrash: Boolean = false,
    val position: Int = 0
)

data class StoredAttachment(
    val sha256: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long
)

data class NoteSummary(
    val id: String,
    val title: String,
    val bodyPreview: String,
    val type: NoteType,
    val isPinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val todoTotal: Int,
    val todoDone: Int,
    val daysEntries: List<DaysEntry>,
    val firstImageAttachment: NoteAttachment?,
    val imageCount: Int,
    val audioCount: Int,
    val references: List<NoteReference> = emptyList()
)

data class NoteDetail(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val body: String = "",
    val type: NoteType = NoteType.NOTE,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val deletedAt: Long? = null,
    val todoItems: List<TodoItem> = emptyList(),
    val daysEntries: List<DaysEntry> = emptyList(),
    val attachments: List<NoteAttachment> = emptyList(),
    val references: List<NoteReference> = emptyList(),
    val blockOrder: List<String> = emptyList()
) {
    fun isMeaningfullyEmpty(): Boolean =
        title.isBlank() &&
            body.isBlank() &&
            todoItems.none { it.text.isNotBlank() } &&
            daysEntries.isEmpty() &&
            attachments.isEmpty() &&
            references.isEmpty()
}

data class DaysReminderTarget(
    val entryId: String,
    val noteId: String,
    val label: String,
    val targetEpochDay: Long,
    val notifyHour: Int,
    val notifyMinute: Int
)
