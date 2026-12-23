package dev.cubewhy.notesapp.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.data.DaysReminderTarget

class DaysReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun syncAll(targets: List<DaysReminderTarget>) {
        val now = System.currentTimeMillis()
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
        val nextIds = mutableSetOf<String>()

        for (target in targets) {
            val triggerAt = DateUtils.millisAtLocalDateTime(
                target.targetEpochDay,
                target.notifyHour,
                target.notifyMinute
            )
            if (triggerAt <= now) {
                cancelByEntryId(target.entryId)
                continue
            }
            scheduleOne(target, triggerAt)
            nextIds.add(target.entryId)
        }

        for (staleId in previousIds - nextIds) {
            cancelByEntryId(staleId)
        }

        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, nextIds).apply()
    }

    private fun scheduleOne(target: DaysReminderTarget, triggerAtMillis: Long) {
        val pendingIntent = buildPendingIntent(
            entryId = target.entryId,
            noteId = target.noteId,
            label = target.label,
            create = true
        ) ?: return

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelByEntryId(entryId: String) {
        val pendingIntent = buildPendingIntent(
            entryId = entryId,
            noteId = "",
            label = "",
            create = false
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(
        entryId: String,
        noteId: String,
        label: String,
        create: Boolean
    ): PendingIntent? {
        val intent = Intent(context, DaysReminderReceiver::class.java).apply {
            action = DaysReminderReceiver.ACTION_REMIND
            putExtra(DaysReminderReceiver.EXTRA_ENTRY_ID, entryId)
            putExtra(DaysReminderReceiver.EXTRA_NOTE_ID, noteId)
            putExtra(DaysReminderReceiver.EXTRA_LABEL, label)
        }
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, entryId.hashCode(), intent, flags)
    }

    private companion object {
        const val PREFS_NAME = "days_reminder_prefs"
        const val KEY_SCHEDULED_IDS = "scheduled_ids"
    }
}
