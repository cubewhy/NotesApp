package dev.cubewhy.notesapp.core

import android.content.Context
import dev.cubewhy.notesapp.data.AttachmentStore
import dev.cubewhy.notesapp.data.BackupManager
import dev.cubewhy.notesapp.data.NotesDbHelper
import dev.cubewhy.notesapp.data.NotesRepository
import dev.cubewhy.notesapp.media.AudioPlaybackController
import dev.cubewhy.notesapp.notify.DaysReminderScheduler

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val preferences = AppPreferences(appContext)
    val dbHelper = NotesDbHelper(appContext)
    val attachmentStore = AttachmentStore(appContext, dbHelper)
    val repository = NotesRepository(dbHelper, attachmentStore)
    val backupManager = BackupManager(appContext, dbHelper, attachmentStore, repository)
    val reminderScheduler = DaysReminderScheduler(appContext)
    val audioPlayback = AudioPlaybackController(appContext)
}
