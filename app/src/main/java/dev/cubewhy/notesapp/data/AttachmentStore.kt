package dev.cubewhy.notesapp.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID

class AttachmentStore(
    private val context: Context,
    private val dbHelper: NotesDbHelper
) {
    val attachmentsDir: File
        get() = File(context.filesDir, ATTACHMENTS_DIR).apply { if (!exists()) mkdirs() }

    /**
     * Hashes currently referenced by an open editor session (including its undo stack),
     * preventing GC from removing files before the user saves or abandons edits.
     */
    private val protectedHashes: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    fun protectHashes(hashes: Collection<String>) {
        protectedHashes.addAll(hashes)
    }

    fun clearProtectedHashes(hashes: Collection<String>) {
        protectedHashes.removeAll(hashes.toSet())
    }

    fun fileFor(sha256: String, extension: String): File {
        val safeExt = sanitizeExtension(extension)
        val fileName = if (safeExt.isEmpty()) sha256 else "$sha256.$safeExt"
        return File(attachmentsDir, fileName)
    }

    fun fileFor(attachment: NoteAttachment): File = fileFor(attachment.sha256, attachment.extension)

    suspend fun importFromUri(uri: Uri, kind: AttachmentKind): Result<NoteAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri)
                    ?: if (kind == AttachmentKind.IMAGE) "image/jpeg" else "audio/mpeg"
                val displayName = resolveDisplayName(uri)
                    ?: if (kind == AttachmentKind.IMAGE) "image" else "audio"
                val ext = resolveExtension(displayName, mimeType, kind)

                val tempFile = File(context.cacheDir, "import_${UUID.randomUUID()}.tmp")
                try {
                    val (sha256, sizeBytes) = resolver.openInputStream(uri)?.use { input ->
                        copyAndHash(input, tempFile)
                    } ?: error("Cannot open input stream")

                    val durationMs = if (kind == AttachmentKind.AUDIO) {
                        extractAudioDurationMs(tempFile)
                    } else 0L

                    val stored = persistHashedFile(tempFile, sha256, ext, mimeType, sizeBytes, durationMs)
                    NoteAttachment(
                        sha256 = stored.sha256,
                        kind = kind,
                        displayName = displayName,
                        mimeType = stored.mimeType,
                        extension = stored.extension,
                        sizeBytes = stored.sizeBytes,
                        durationMs = stored.durationMs
                    )
                } finally {
                    if (tempFile.exists()) tempFile.delete()
                }
            }
        }

    suspend fun importFromFile(
        sourceFile: File,
        kind: AttachmentKind,
        displayName: String,
        mimeType: String,
        extension: String,
        deleteSource: Boolean = true
    ): Result<NoteAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val safeExt = sanitizeExtension(extension)
            val (sha256, sizeBytes) = FileInputStream(sourceFile).use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                    total += read
                }
                digest.digest().toHexString() to total
            }

            val durationMs = if (kind == AttachmentKind.AUDIO) {
                extractAudioDurationMs(sourceFile)
            } else 0L

            val stored = persistHashedFile(sourceFile, sha256, safeExt, mimeType, sizeBytes, durationMs)
            if (deleteSource && sourceFile.exists() && sourceFile.absolutePath != fileFor(sha256, safeExt).absolutePath) {
                sourceFile.delete()
            }

            NoteAttachment(
                sha256 = stored.sha256,
                kind = kind,
                displayName = displayName,
                mimeType = stored.mimeType,
                extension = stored.extension,
                sizeBytes = stored.sizeBytes,
                durationMs = stored.durationMs
            )
        }
    }

    private fun persistHashedFile(
        sourceFile: File,
        sha256: String,
        ext: String,
        mimeType: String,
        sizeBytes: Long,
        durationMs: Long
    ): StoredAttachment {
        val target = fileFor(sha256, ext)
        if (!target.exists()) {
            val moved = sourceFile.renameTo(target)
            if (!moved) {
                sourceFile.copyTo(target, overwrite = false)
            }
        }

        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put("sha256", sha256)
                put("extension", ext)
                put("mime_type", mimeType)
                put("size_bytes", sizeBytes)
                put("duration_ms", durationMs)
                put("created_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                "attachments",
                null,
                cv,
                android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
            )
        }

        return StoredAttachment(
            sha256 = sha256,
            extension = ext,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            durationMs = durationMs
        )
    }

    /**
     * Deletes unreferenced attachment metadata rows and orphaned files on disk.
     * Skips hashes currently protected by an active editor session.
     */
    suspend fun collectGarbage(): Int = withContext(Dispatchers.IO) {
        val protectedSnapshot = synchronized(protectedHashes) { protectedHashes.toSet() }
        val activeHashes = mutableSetOf<String>()
        var removedCount = 0

        synchronized(dbHelper.dbLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                if (protectedSnapshot.isEmpty()) {
                    removedCount += db.delete(
                        "attachments",
                        "sha256 NOT IN (SELECT DISTINCT sha256 FROM note_attachments)",
                        null
                    )
                } else {
                    val placeholders = protectedSnapshot.joinToString(",") { "?" }
                    removedCount += db.delete(
                        "attachments",
                        "sha256 NOT IN (SELECT DISTINCT sha256 FROM note_attachments) AND sha256 NOT IN ($placeholders)",
                        protectedSnapshot.toTypedArray()
                    )
                }

                db.rawQuery("SELECT sha256 FROM attachments", null).use { c ->
                    while (c.moveToNext()) {
                        activeHashes.add(c.getString(0))
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        val keepSet = activeHashes + protectedSnapshot
        attachmentsDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val hashStem = file.name.substringBefore('.')
            if (hashStem !in keepSet) {
                if (file.delete()) {
                    removedCount++
                }
            }
        }
        removedCount
    }

    suspend fun countStoredFiles(): Int = withContext(Dispatchers.IO) {
        attachmentsDir.listFiles()?.count { it.isFile } ?: 0
    }

    private fun copyAndHash(input: java.io.InputStream, outputFile: File): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        FileOutputStream(outputFile).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                out.write(buffer, 0, read)
                total += read
            }
        }
        return digest.digest().toHexString() to total
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun resolveExtension(displayName: String, mimeType: String, kind: AttachmentKind): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName.isNotEmpty() && fromName.length <= 8) return sanitizeExtension(fromName)
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
        if (!fromMime.isNullOrEmpty()) return sanitizeExtension(fromMime)
        return if (kind == AttachmentKind.IMAGE) "jpg" else "m4a"
    }

    private fun sanitizeExtension(ext: String): String =
        ext.lowercase().filter { it.isLetterOrDigit() }.take(8)

    private fun extractAudioDurationMs(file: File): Long {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        }.getOrDefault(0L)
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02x".format(it) }

    companion object {
        const val ATTACHMENTS_DIR = "attachments"
    }
}
