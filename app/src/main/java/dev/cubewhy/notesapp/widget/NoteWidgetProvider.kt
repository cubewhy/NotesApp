package dev.cubewhy.notesapp.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class NoteWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NoteGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PIN_WIDGET_CALLBACK -> {
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val noteId = intent.getStringExtra(EXTRA_NOTE_ID)
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && !noteId.isNullOrBlank()) {
                    NoteWidgetPrefs.setNoteId(context, appWidgetId, noteId)
                    val pendingResult = goAsync()
                    scope.launch {
                        try {
                            updateSingleWidget(context.applicationContext, appWidgetId)
                            scheduleNextMidnightUpdate(context.applicationContext)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
                return
            }

            ACTION_MIDNIGHT_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val appContext = context.applicationContext
                val pendingResult = goAsync()
                scope.launch {
                    try {
                        updateAllWidgets(appContext)
                        scheduleNextMidnightUpdate(appContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
                return
            }
        }
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMidnightUpdate(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleNextMidnightUpdate(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { NoteWidgetPrefs.remove(context, it) }
        super.onDeleted(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        cancelMidnightUpdate(context)
        super.onDisabled(context)
    }

    companion object {
        private const val ACTION_PIN_WIDGET_CALLBACK = "dev.cubewhy.notesapp.action.PIN_WIDGET_CALLBACK"
        private const val ACTION_MIDNIGHT_REFRESH = "dev.cubewhy.notesapp.action.MIDNIGHT_WIDGET_REFRESH"
        private const val REQUEST_CODE_MIDNIGHT = 41001
        private const val EXTRA_NOTE_ID = "extra_note_id"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun requestPinNoteWidget(context: Context, noteId: String): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            if (!manager.isRequestPinAppWidgetSupported) return false

            val provider = ComponentName(appContext, NoteWidgetProvider::class.java)
            val callbackIntent = Intent(appContext, NoteWidgetProvider::class.java).apply {
                action = ACTION_PIN_WIDGET_CALLBACK
                putExtra(EXTRA_NOTE_ID, noteId)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val successCallback = PendingIntent.getBroadcast(
                appContext,
                noteId.hashCode(),
                callbackIntent,
                flags
            )
            return manager.requestPinAppWidget(provider, null, successCallback)
        }

        fun requestUpdateAll(context: Context) {
            val appContext = context.applicationContext
            scope.launch {
                updateAllWidgets(appContext)
            }
        }

        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = GlanceAppWidgetManager(appContext)
            val now = System.currentTimeMillis()
            manager.getGlanceIds(NoteGlanceWidget::class.java).forEach { glanceId ->
                val appWidgetId = manager.getAppWidgetId(glanceId)
                val noteId = NoteWidgetPrefs.getNoteId(appWidgetId = appWidgetId, context = appContext)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[NoteGlanceWidget.REFRESH_VERSION_KEY] = now
                    if (noteId != null) {
                        prefs[NoteGlanceWidget.NOTE_ID_KEY] = noteId
                    } else {
                        prefs.remove(NoteGlanceWidget.NOTE_ID_KEY)
                    }
                }
            }
            NoteGlanceWidget().updateAll(appContext)
        }

        fun scheduleNextMidnightUpdate(context: Context) {
            val appContext = context.applicationContext
            val widgetManager = AppWidgetManager.getInstance(appContext)
            val ids = widgetManager.getAppWidgetIds(
                ComponentName(appContext, NoteWidgetProvider::class.java)
            )
            if (ids.isEmpty()) {
                cancelMidnightUpdate(appContext)
                return
            }

            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return
            val nextMidnightMs = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 1)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC,
                nextMidnightMs,
                midnightPendingIntent(appContext)
            )
        }

        fun cancelMidnightUpdate(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(midnightPendingIntent(appContext))
        }

        private fun midnightPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, NoteWidgetProvider::class.java).apply {
                action = ACTION_MIDNIGHT_REFRESH
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_MIDNIGHT,
                intent,
                flags
            )
        }

        suspend fun updateSingleWidget(context: Context, appWidgetId: Int) {
            val appContext = context.applicationContext
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            val noteId = NoteWidgetPrefs.getNoteId(appContext, appWidgetId)
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[NoteGlanceWidget.REFRESH_VERSION_KEY] = System.currentTimeMillis()
                if (noteId != null) {
                    prefs[NoteGlanceWidget.NOTE_ID_KEY] = noteId
                } else {
                    prefs.remove(NoteGlanceWidget.NOTE_ID_KEY)
                }
            }
            NoteGlanceWidget().update(appContext, glanceId)
        }
    }
}
