package dev.cubewhy.notesapp.data.importer

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.webkit.MimeTypeMap
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.data.AttachmentKind
import dev.cubewhy.notesapp.data.AttachmentStore
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteDetail
import dev.cubewhy.notesapp.data.NoteType
import dev.cubewhy.notesapp.data.NotesRepository
import dev.cubewhy.notesapp.data.TodoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class NotallyXImporter(
    private val attachmentStore: AttachmentStore,
    private val repository: NotesRepository
) : ExternalNoteImporter {

    override val id: String = "notallyx"
    override val displayNameRes: Int = R.string.import_source_notallyx
    override val descriptionRes: Int = R.string.import_source_notallyx_desc
    override val supportedMimeTypes: Array<String> =
        arrayOf("application/zip", "application/octet-stream", "*/*")

    override suspend fun requiresPassword(context: Context, uri: Uri): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempZip = copyUriToTempZip(context, uri)
                try {
                    ZipFile(tempZip).isEncrypted
                } finally {
                    tempZip.delete()
                }
            }
        }

    override suspend fun importFromUri(
        context: Context,
        uri: Uri,
        password: String
    ): ExternalImportResult = withContext(Dispatchers.IO) {
        val tempZip = try {
            copyUriToTempZip(context, uri)
        } catch (e: Exception) {
            return@withContext ExternalImportResult.Error(e.message ?: "Failed to read archive")
        }
        val extractDir = File(context.cacheDir, "notallyx_import_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val zipFile = if (password.isNotEmpty()) {
                ZipFile(tempZip, password.toCharArray())
            } else {
                ZipFile(tempZip)
            }

            if (zipFile.isEncrypted && password.isEmpty()) {
                return@withContext ExternalImportResult.WrongPassword
            }

            val extractRoot = extractDir.canonicalPath + File.separator
            for (header in zipFile.fileHeaders) {
                val resolved = File(extractDir, header.fileName).canonicalPath
                if (resolved != extractDir.canonicalPath && !resolved.startsWith(extractRoot)) {
                    return@withContext ExternalImportResult.Error("Archive contains unsafe path entry")
                }
            }

            zipFile.extractAll(extractDir.absolutePath)

            val dbFile = findDatabaseFile(extractDir)
                ?: return@withContext ExternalImportResult.Error(
                    "Archive does not contain a valid NotallyDatabase SQLite file"
                )
            val baseDir = dbFile.parentFile ?: extractDir
            val imagesDir = findSubdirectoryIgnoreCase(baseDir, "Images")
                ?: findSubdirectoryIgnoreCase(extractDir, "Images")
            val audiosDir = findSubdirectoryIgnoreCase(baseDir, "Audios")
                ?: findSubdirectoryIgnoreCase(extractDir, "Audios")

            val parsedNotes = readNotallyDatabase(dbFile)
            var importedNotes = 0
            var importedTrashedNotes = 0
            var importedAttachments = 0
            var skippedNotes = 0

            for (raw in parsedNotes) {
                val attachments = mutableListOf<NoteAttachment>()
                var position = 0

                if (imagesDir != null) {
                    for (imgRef in raw.images) {
                        val file = resolveMediaFile(imagesDir, imgRef.fileName) ?: continue
                        val ext = resolveExtension(file.name, imgRef.mimeType, AttachmentKind.IMAGE)
                        val mime = imgRef.mimeType.ifBlank { resolveMimeType(ext, AttachmentKind.IMAGE) }
                        attachmentStore.importFromFile(
                            sourceFile = file,
                            kind = AttachmentKind.IMAGE,
                            displayName = file.name,
                            mimeType = mime,
                            extension = ext,
                            deleteSource = false
                        ).onSuccess { att ->
                            attachments.add(att.copy(position = position++))
                            importedAttachments++
                        }
                    }
                }

                if (audiosDir != null) {
                    for (audioRef in raw.audios) {
                        val file = resolveMediaFile(audiosDir, audioRef.fileName) ?: continue
                        val ext = resolveExtension(file.name, audioRef.mimeType, AttachmentKind.AUDIO)
                        val mime = audioRef.mimeType.ifBlank { resolveMimeType(ext, AttachmentKind.AUDIO) }
                        attachmentStore.importFromFile(
                            sourceFile = file,
                            kind = AttachmentKind.AUDIO,
                            displayName = file.name,
                            mimeType = mime,
                            extension = ext,
                            deleteSource = false
                        ).onSuccess { att ->
                            val finalDuration = if (att.durationMs > 0L) att.durationMs else audioRef.durationMs
                            attachments.add(att.copy(durationMs = finalDuration, position = position++))
                            importedAttachments++
                        }
                    }
                }

                val now = System.currentTimeMillis()
                val createdAt = raw.timestamp.takeIf { it > 0L } ?: now
                val updatedAt = raw.modifiedTimestamp.takeIf { it > 0L } ?: createdAt
                val isDeleted = raw.folder.equals("DELETED", ignoreCase = true)
                val deletedAt = if (isDeleted) updatedAt else null
                val noteType = if (raw.type.equals("LIST", ignoreCase = true) || raw.todoItems.isNotEmpty()) {
                    NoteType.TODO
                } else {
                    NoteType.NOTE
                }

                val detail = NoteDetail(
                    id = UUID.randomUUID().toString(),
                    title = raw.title,
                    body = raw.body,
                    type = noteType,
                    isPinned = raw.pinned,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    deletedAt = deletedAt,
                    todoItems = raw.todoItems,
                    daysEntries = emptyList(),
                    attachments = attachments,
                    blockOrder = emptyList()
                )

                if (detail.isMeaningfullyEmpty()) {
                    skippedNotes++
                    continue
                }

                repository.saveNote(detail, runGc = false, touchUpdatedAt = false)
                importedNotes++
                if (isDeleted) {
                    importedTrashedNotes++
                }
            }

            ExternalImportResult.Success(
                ExternalImportSummary(
                    importedNotes = importedNotes,
                    importedTrashedNotes = importedTrashedNotes,
                    importedAttachments = importedAttachments,
                    skippedNotes = skippedNotes
                )
            )
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD ||
                e.message?.contains("password", ignoreCase = true) == true
            ) {
                ExternalImportResult.WrongPassword
            } else {
                ExternalImportResult.Error(e.message ?: "Invalid ZIP archive")
            }
        } catch (e: Exception) {
            ExternalImportResult.Error(e.message ?: "Import failed")
        } finally {
            tempZip.delete()
            extractDir.deleteRecursively()
        }
    }

    private data class RawMediaRef(
        val fileName: String,
        val mimeType: String = "",
        val durationMs: Long = 0L
    )

    private data class RawNotallyNote(
        val type: String,
        val folder: String,
        val title: String,
        val body: String,
        val pinned: Boolean,
        val timestamp: Long,
        val modifiedTimestamp: Long,
        val todoItems: List<TodoItem>,
        val images: List<RawMediaRef>,
        val audios: List<RawMediaRef>
    )

    private fun readNotallyDatabase(dbFile: File): List<RawNotallyNote> {
        val results = mutableListOf<RawNotallyNote>()
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("SELECT * FROM BaseNote ORDER BY timestamp ASC", null).use { cursor ->
                val typeIdx = cursor.getColumnIndex("type")
                val folderIdx = cursor.getColumnIndex("folder")
                val titleIdx = cursor.getColumnIndex("title")
                val bodyIdx = cursor.getColumnIndex("body")
                val pinnedIdx = cursor.getColumnIndex("pinned")
                val timestampIdx = cursor.getColumnIndex("timestamp")
                val modifiedIdx = cursor.getColumnIndex("modifiedTimestamp")
                val itemsIdx = cursor.getColumnIndex("items")
                val imagesIdx = cursor.getColumnIndex("images")
                val audiosIdx = cursor.getColumnIndex("audios")

                while (cursor.moveToNext()) {
                    val type = cursor.optString(typeIdx, "NOTE")
                    val folder = cursor.optString(folderIdx, "NOTES")
                    val title = cursor.optString(titleIdx, "")
                    val body = cursor.optString(bodyIdx, "")
                    val pinned = cursor.optInt(pinnedIdx, 0) != 0
                    val timestamp = cursor.optLong(timestampIdx, 0L)
                    val modifiedTimestamp = cursor.optLong(modifiedIdx, timestamp)
                    val itemsJson = cursor.optString(itemsIdx, "[]")
                    val imagesJson = cursor.optString(imagesIdx, "[]")
                    val audiosJson = cursor.optString(audiosIdx, "[]")

                    results.add(
                        RawNotallyNote(
                            type = type,
                            folder = folder,
                            title = title,
                            body = body,
                            pinned = pinned,
                            timestamp = timestamp,
                            modifiedTimestamp = modifiedTimestamp,
                            todoItems = parseTodoItems(itemsJson),
                            images = parseImages(imagesJson),
                            audios = parseAudios(audiosJson)
                        )
                    )
                }
            }
        } finally {
            db.close()
        }
        return results
    }

    private fun parseTodoItems(rawJson: String): List<TodoItem> {
        if (rawJson.isBlank()) return emptyList()
        val parsed = mutableListOf<TodoItem>()
        runCatching {
            val array = JSONArray(rawJson)
            fun appendArray(arr: JSONArray, inheritedChild: Boolean) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawText = obj.optString("body", obj.optString("text", ""))
                    val checked = obj.optBoolean("checked", obj.optBoolean("isDone", false))
                    val isChild = inheritedChild || obj.optBoolean("isChild", false)
                    val displayText = if (isChild && rawText.isNotBlank()) "↳ $rawText" else rawText
                    parsed.add(
                        TodoItem(
                            id = UUID.randomUUID().toString(),
                            text = displayText,
                            isDone = checked,
                            position = parsed.size
                        )
                    )
                    val children = obj.optJSONArray("children")
                    if (children != null && children.length() > 0) {
                        appendArray(children, inheritedChild = true)
                    }
                }
            }
            appendArray(array, inheritedChild = false)
        }
        return parsed
    }

    private fun parseImages(rawJson: String): List<RawMediaRef> {
        if (rawJson.isBlank()) return emptyList()
        val list = mutableListOf<RawMediaRef>()
        runCatching {
            val array = JSONArray(rawJson)
            for (i in 0 until array.length()) {
                val entry = array.opt(i) ?: continue
                when (entry) {
                    is JSONObject -> {
                        val name = entry.optString("localName", entry.optString("name", "")).trim()
                        val mime = entry.optString("mimeType", "").trim()
                        if (name.isNotEmpty()) {
                            list.add(RawMediaRef(fileName = name, mimeType = mime))
                        }
                    }

                    is String -> {
                        val name = entry.trim()
                        if (name.isNotEmpty()) {
                            list.add(RawMediaRef(fileName = name))
                        }
                    }
                }
            }
        }
        return list
    }

    private fun parseAudios(rawJson: String): List<RawMediaRef> {
        if (rawJson.isBlank()) return emptyList()
        val list = mutableListOf<RawMediaRef>()
        runCatching {
            val array = JSONArray(rawJson)
            for (i in 0 until array.length()) {
                val entry = array.opt(i) ?: continue
                when (entry) {
                    is JSONObject -> {
                        val name = entry.optString("name", entry.optString("localName", "")).trim()
                        val duration = entry.optLong("duration", 0L).coerceAtLeast(0L)
                        val mime = entry.optString("mimeType", "").trim()
                        if (name.isNotEmpty()) {
                            list.add(RawMediaRef(fileName = name, mimeType = mime, durationMs = duration))
                        }
                    }

                    is String -> {
                        val name = entry.trim()
                        if (name.isNotEmpty()) {
                            list.add(RawMediaRef(fileName = name))
                        }
                    }
                }
            }
        }
        return list
    }

    private fun findDatabaseFile(root: File): File? {
        val direct = File(root, DB_FILE_NAME)
        if (direct.isFile && isValidSqliteFile(direct)) return direct
        return root.walkTopDown()
            .firstOrNull { file ->
                file.isFile &&
                    (file.name.equals(DB_FILE_NAME, ignoreCase = true) ||
                        file.name.equals("$DB_FILE_NAME.db", ignoreCase = true)) &&
                    isValidSqliteFile(file)
            }
    }

    private fun findSubdirectoryIgnoreCase(parent: File, name: String): File? {
        val direct = File(parent, name)
        if (direct.isDirectory) return direct
        return parent.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(name, ignoreCase = true) }
    }

    private fun resolveMediaFile(dir: File, fileName: String): File? {
        val safeName = File(fileName).name
        val direct = File(dir, safeName)
        if (direct.isFile) return direct
        return dir.listFiles()?.firstOrNull { it.isFile && it.name.equals(safeName, ignoreCase = true) }
    }

    private fun resolveExtension(fileName: String, mimeType: String, kind: AttachmentKind): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase()
        if (fromName.isNotEmpty() && fromName.length <= 8) return fromName
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
        if (!fromMime.isNullOrEmpty()) return fromMime
        return if (kind == AttachmentKind.IMAGE) "jpg" else "m4a"
    }

    private fun resolveMimeType(ext: String, kind: AttachmentKind): String {
        val fromExt = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
        if (!fromExt.isNullOrBlank()) return fromExt
        return if (kind == AttachmentKind.IMAGE) "image/jpeg" else "audio/mp4"
    }

    private fun copyUriToTempZip(context: Context, sourceUri: Uri): File {
        val tempZip = File(context.cacheDir, "external_import_${UUID.randomUUID()}.zip")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(tempZip).use { out -> input.copyTo(out) }
        } ?: error("Cannot open selected archive")
        return tempZip
    }

    private fun isValidSqliteFile(file: File): Boolean {
        if (file.length() < 16) return false
        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        return String(header, Charsets.US_ASCII) == "SQLite format 3\u0000"
    }

    private fun Cursor.optString(index: Int, default: String): String =
        if (index >= 0 && !isNull(index)) getString(index) ?: default else default

    private fun Cursor.optInt(index: Int, default: Int): Int =
        if (index >= 0 && !isNull(index)) getInt(index) else default

    private fun Cursor.optLong(index: Int, default: Long): Long =
        if (index >= 0 && !isNull(index)) getLong(index) else default

    companion object {
        private const val DB_FILE_NAME = "NotallyDatabase"
    }
}
