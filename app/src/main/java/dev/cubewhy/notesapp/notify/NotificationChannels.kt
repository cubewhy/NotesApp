package dev.cubewhy.notesapp.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import dev.cubewhy.notesapp.R

object NotificationChannels {
    const val DAYS_CHANNEL_ID = "days_reminders"
    const val AUDIO_CHANNEL_ID = "audio_playback"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val daysChannel = NotificationChannel(
            DAYS_CHANNEL_ID,
            context.getString(R.string.days_notification_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.days_notification_channel_desc)
            enableVibration(true)
        }

        val audioChannel = NotificationChannel(
            AUDIO_CHANNEL_ID,
            context.getString(R.string.audio_notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.audio_notification_channel_desc)
            setShowBadge(false)
        }

        manager.createNotificationChannel(daysChannel)
        manager.createNotificationChannel(audioChannel)
    }
}
