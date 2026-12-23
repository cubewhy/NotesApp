package dev.cubewhy.notesapp.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed class ImportResult {
    data object Success : ImportResult()
    data object WrongPassword : ImportResult()
    data class Error(val message: String) : ImportResult()
}

class BackupManager(
    private val context: Context,
    private val dbHelper: NotesDbHelper,
    private val attachmentStore: AttachmentStore,
    private val repository: NotesRepository
) {
    fun buildBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "notes_backup_$stamp.zip"
    }

    suspend fun exportToUri(targetUri: Uri, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempZip = createBackupArchive(password)
                try {
                    context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                        FileInputStream(tempZip).use { input -> input.copyTo(out) }
                    } ?: error("Cannot open output stream")
                    Unit
                } finally {
                    tempZip.delete()
                }
            }
        }

    suspend fun exportToTreeUri(treeUri: Uri, password: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tree = DocumentFile.fromTreeUri(context, treeUri)
                    ?: error("Invalid backup directory")
                val fileName = buildBackupFileName()
                val doc = tree.createFile("application/zip", fileName)
                    ?: error("Cannot create backup file in selected folder")
                val tempZip = createBackupArchive(password)
                try {
                    context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
                        FileInputStream(tempZip).use { input -> input.copyTo(out) }
                    } ?: error("Cannot write backup file")
                    pruneOldAutoBackups(tree)
                    doc.uri
                } finally {
                    tempZip.delete()
                }
            }
        }

    private fun pruneOldAutoBackups(tree: DocumentFile, keepLatest: Int = 10) {
        runCatching {
            val backups = tree.listFiles()
                .filter { it.isFile && (it.name?.startsWith("notes_backup_") == true) && (it.name?.endsWith(".zip") == true) }
                .sortedByDescending { it.name.orEmpty() }
            backups.drop(keepLatest).forEach { it.delete() }
        }
    }

    private fun createBackupArchive(password: String): File {
        val stagingDir = File(context.cacheDir, "backup_stage_${UUID.randomUUID()}").apply { mkdirs() }
        val tempZip = File(context.cacheDir, "backup_${UUID.randomUUID()}.zip")
        try {
            val dbCopy = File(stagingDir, NotesDbHelper.DB_NAME)
            synchronized(dbHelper.dbLock) {
                // Close briefly to flush pages and guarantee a spotless SQLite file copy.
                dbHelper.close()
                val sourceDb = dbHelper.dbFile
                if (sourceDb.exists()) {
                    sourceDb.copyTo(dbCopy, overwrite = true)
                } else {
                    // Trigger creation if DB has not been opened yet.
                    dbHelper.readableDatabase
                    dbHelper.close()
                    dbHelper.dbFile.copyTo(dbCopy, overwrite = true)
                }
            }

            val manifest = JSONObject().apply {
                put("formatVersion", 1)
                put("exportedAt", System.currentTimeMillis())
                put("dbVersion", NotesDbHelper.DB_VERSION)
                put("encrypted", password.isNotEmpty())
            }
            File(stagingDir, MANIFEST_NAME).writeText(manifest.toString(2))

            val zipFile = if (password.isNotEmpty()) {
                ZipFile(tempZip, password.toCharArray())
            } else {
                ZipFile(tempZip)
            }

            val params = ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                compressionLevel = CompressionLevel.NORMAL
                if (password.isNotEmpty()) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }

            zipFile.addFile(dbCopy, params)
            zipFile.addFile(File(stagingDir, MANIFEST_NAME), params)

            val attachDir = attachmentStore.attachmentsDir
            if (attachDir.exists() && (attachDir.listFiles()?.isNotEmpty() == true)) {
                zipFile.addFolder(attachDir, params)
            }
            return tempZip
        } catch (e: Exception) {
            tempZip.delete()
            throw e
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    suspend fun isArchiveEncrypted(sourceUri: Uri): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val tempZip = copyUriToTempZip(sourceUri)
            try {
                ZipFile(tempZip).isEncrypted
            } finally {
                tempZip.delete()
            }
        }
    }

    suspend fun importFromUri(sourceUri: Uri, password: String): ImportResult =
        withContext(Dispatchers.IO) {
            val tempZip = try {
                copyUriToTempZip(sourceUri)
            } catch (e: Exception) {
                return@withContext ImportResult.Error(e.message ?: "Failed to read archive")
            }
            val extractDir = File(context.cacheDir, "restore_stage_${UUID.randomUUID()}").apply { mkdirs() }
            try {
                val zipFile = if (password.isNotEmpty()) {
                    ZipFile(tempZip, password.toCharArray())
                } else {
                    ZipFile(tempZip)
                }

                if (zipFile.isEncrypted && password.isEmpty()) {
                    return@withContext ImportResult.WrongPassword
                }

                val extractRoot = extractDir.canonicalPath + File.separator
                for (header in zipFile.fileHeaders) {
                    val resolved = File(extractDir, header.fileName).canonicalPath
                    if (resolved != extractDir.canonicalPath && !resolved.startsWith(extractRoot)) {
                        return@withContext ImportResult.Error("Archive contains unsafe path entry")
                    }
                }

                zipFile.extractAll(extractDir.absolutePath)

                val extractedDb = File(extractDir, NotesDbHelper.DB_NAME)
                if (!extractedDb.exists() || !isValidSqliteFile(extractedDb)) {
                    return@withContext ImportResult.Error("Backup archive does not contain a valid SQLite database")
                }

                synchronized(dbHelper.dbLock) {
                    dbHelper.close()
                    val dbFile = dbHelper.dbFile
                    dbFile.parentFile?.mkdirs()
                    // Remove stale journal/WAL sidecars before replacing database file.
                    File(dbFile.path + "-wal").delete()
                    File(dbFile.path + "-shm").delete()
                    File(dbFile.path + "-journal").delete()
                    extractedDb.copyTo(dbFile, overwrite = true)

                    val extractedAttachments = File(extractDir, AttachmentStore.ATTACHMENTS_DIR)
                    val targetAttachments = attachmentStore.attachmentsDir
                    targetAttachments.listFiles()?.forEach { it.deleteRecursively() }
                    if (extractedAttachments.exists()) {
                        extractedAttachments.listFiles()?.forEach { src ->
                            if (src.isFile) {
                                src.copyTo(File(targetAttachments, src.name), overwrite = true)
                            }
                        }
                    }
                    // Verify DB opens cleanly.
                    dbHelper.readableDatabase
                }

                repository.notifyChanged()
                ImportResult.Success
            } catch (e: ZipException) {
                if (e.type == ZipException.Type.WRONG_PASSWORD ||
                    e.message?.contains("password", ignoreCase = true) == true
                ) {
                    ImportResult.WrongPassword
                } else {
                    ImportResult.Error(e.message ?: "Invalid archive")
                }
            } catch (e: Exception) {
                ImportResult.Error(e.message ?: "Restore failed")
            } finally {
                tempZip.delete()
                extractDir.deleteRecursively()
            }
        }

    private fun copyUriToTempZip(sourceUri: Uri): File {
        val tempZip = File(context.cacheDir, "import_${UUID.randomUUID()}.zip")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(tempZip).use { out -> input.copyTo(out) }
        } ?: error("Cannot open selected backup archive")
        return tempZip
    }

    private fun isValidSqliteFile(file: File): Boolean {
        if (file.length() < 16) return false
        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        return String(header, Charsets.US_ASCII) == "SQLite format 3\u0000"
    }

    companion object {
        private const val MANIFEST_NAME = "manifest.json"
    }
}
