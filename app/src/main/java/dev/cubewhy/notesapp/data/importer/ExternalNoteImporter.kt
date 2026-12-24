package dev.cubewhy.notesapp.data.importer

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes

data class ExternalImportSummary(
    val importedNotes: Int,
    val importedTrashedNotes: Int,
    val importedAttachments: Int,
    val skippedNotes: Int = 0
)

sealed class ExternalImportResult {
    data class Success(val summary: ExternalImportSummary) : ExternalImportResult()
    data object WrongPassword : ExternalImportResult()
    data class Error(val message: String) : ExternalImportResult()
}

interface ExternalNoteImporter {
    val id: String

    @get:StringRes
    val displayNameRes: Int

    @get:StringRes
    val descriptionRes: Int

    val supportedMimeTypes: Array<String>

    suspend fun requiresPassword(context: Context, uri: Uri): Result<Boolean>

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        password: String
    ): ExternalImportResult
}

class ExternalImportManager(
    private val context: Context,
    val importers: List<ExternalNoteImporter>
) {
    suspend fun requiresPassword(importer: ExternalNoteImporter, uri: Uri): Result<Boolean> =
        importer.requiresPassword(context, uri)

    suspend fun importFromUri(
        importer: ExternalNoteImporter,
        uri: Uri,
        password: String
    ): ExternalImportResult = importer.importFromUri(context, uri, password)
}
