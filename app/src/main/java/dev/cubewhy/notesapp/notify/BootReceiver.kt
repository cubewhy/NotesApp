package dev.cubewhy.notesapp.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.widget.NoteWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as? NotesApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val targets = app.container.repository.getAllActiveDaysReminders()
                app.container.reminderScheduler.syncAll(targets)
                NoteWidgetProvider.updateAllWidgets(app)
                NoteWidgetProvider.scheduleNextMidnightUpdate(app)
            } finally {
                pending.finish()
            }
        }
    }
}
