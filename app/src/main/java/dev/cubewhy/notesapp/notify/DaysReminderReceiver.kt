package dev.cubewhy.notesapp.notify

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.cubewhy.notesapp.MainActivity
import dev.cubewhy.notesapp.R

class DaysReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMIND) return

        NotificationChannels.ensureCreated(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID).orEmpty()
        val noteId = intent.getStringExtra(EXTRA_NOTE_ID).orEmpty()
        val rawLabel = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val eventName = rawLabel.ifBlank { context.getString(R.string.days_notification_default_event) }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (noteId.isNotEmpty()) {
                putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, noteId)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            entryId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.DAYS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_days)
            .setContentTitle(context.getString(R.string.days_notification_title, eventName))
            .setContentText(context.getString(R.string.days_notification_body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(entryId.hashCode(), notification)
        }
    }

    companion object {
        const val ACTION_REMIND = "dev.cubewhy.notesapp.ACTION_DAYS_REMIND"
        const val EXTRA_ENTRY_ID = "extra_entry_id"
        const val EXTRA_NOTE_ID = "extra_note_id"
        const val EXTRA_LABEL = "extra_label"
    }
}
