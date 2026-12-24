package dev.cubewhy.notesapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

class NotesDbHelper(private val appContext: Context) :
    SQLiteOpenHelper(appContext, DB_NAME, null, DB_VERSION) {

    val dbFile: File
        get() = appContext.getDatabasePath(DB_NAME)

    val dbLock = Any()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        // Single-file journal keeps backup zip exports self-contained without -wal/-shm sidecars.
        db.disableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notes (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL DEFAULT '',
                body TEXT NOT NULL DEFAULT '',
                type TEXT NOT NULL DEFAULT 'NOTE',
                is_pinned INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                deleted_at INTEGER,
                block_order TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_notes_deleted_pinned_updated ON notes(deleted_at, is_pinned DESC, updated_at DESC)")

        db.execSQL(
            """
            CREATE TABLE todo_items (
                id TEXT PRIMARY KEY,
                note_id TEXT NOT NULL,
                content TEXT NOT NULL DEFAULT '',
                is_done INTEGER NOT NULL DEFAULT 0,
                position INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_todo_note_id ON todo_items(note_id, position)")

        db.execSQL(
            """
            CREATE TABLE days_entries (
                id TEXT PRIMARY KEY,
                note_id TEXT NOT NULL,
                label TEXT NOT NULL DEFAULT '',
                target_epoch_day INTEGER NOT NULL,
                mode TEXT NOT NULL DEFAULT 'AUTO',
                notify_enabled INTEGER NOT NULL DEFAULT 0,
                notify_hour INTEGER NOT NULL DEFAULT 9,
                notify_minute INTEGER NOT NULL DEFAULT 0,
                position INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_days_note_id ON days_entries(note_id, position)")

        db.execSQL(
            """
            CREATE TABLE attachments (
                sha256 TEXT PRIMARY KEY,
                extension TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                size_bytes INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE note_attachments (
                id TEXT PRIMARY KEY,
                note_id TEXT NOT NULL,
                sha256 TEXT NOT NULL,
                kind TEXT NOT NULL,
                display_name TEXT NOT NULL DEFAULT '',
                position INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE,
                FOREIGN KEY(sha256) REFERENCES attachments(sha256) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_note_attachments_note ON note_attachments(note_id, position)")
        db.execSQL("CREATE INDEX idx_note_attachments_sha ON note_attachments(sha256)")
        createNoteReferencesTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE notes ADD COLUMN block_order TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 3) {
            createNoteReferencesTable(db)
        }
    }

    private fun createNoteReferencesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS note_references (
                id TEXT PRIMARY KEY,
                note_id TEXT NOT NULL,
                target_note_id TEXT NOT NULL,
                position INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(note_id) REFERENCES notes(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_note_references_note ON note_references(note_id, position)")
    }

    fun closeSafely() {
        synchronized(dbLock) {
            close()
        }
    }

    companion object {
        const val DB_NAME = "notes.db"
        const val DB_VERSION = 3
    }
}
