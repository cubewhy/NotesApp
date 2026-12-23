package dev.cubewhy.notesapp.core

import android.content.res.Resources
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.data.DaysMode
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SimpleDate(val year: Int, val month: Int, val day: Int)

object DateUtils {
    /**
     * Exact proleptic Gregorian date -> epoch day (1970-01-01 = 0).
     * Avoids java.time (API 26+) and DST off-by-one bugs.
     */
    fun epochDayFromDate(year: Int, month: Int, day: Int): Long {
        val y = year - if (month <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    fun dateFromEpochDay(epochDay: Long): SimpleDate {
        val z = epochDay + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + if (mp < 10L) 3L else -9L
        val year = y + if (m <= 2L) 1L else 0L
        return SimpleDate(year.toInt(), m.toInt(), d.toInt())
    }

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return epochDayFromDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochDayFromMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return epochDayFromDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochDayToLocalMidnightMillis(epochDay: Long): Long =
        millisAtLocalDateTime(epochDay, 0, 0)

    fun millisAtLocalDateTime(epochDay: Long, hour: Int, minute: Int): Long {
        val d = dateFromEpochDay(epochDay)
        return Calendar.getInstance().apply {
            clear()
            set(d.year, d.month - 1, d.day, hour.coerceIn(0, 23), minute.coerceIn(0, 59), 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** UTC midnight millis used by Material3 DatePicker. */
    fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * 86_400_000L

    fun utcMillisToEpochDay(utcMillis: Long): Long = Math.floorDiv(utcMillis, 86_400_000L)

    fun formatEpochDay(epochDay: Long, locale: Locale = Locale.getDefault()): String {
        val millis = epochDayToLocalMidnightMillis(epochDay)
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
    }

    fun formatDateTime(millis: Long, locale: Locale = Locale.getDefault()): String {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
            .format(Date(millis))
    }

    fun formatShortDate(millis: Long, locale: Locale = Locale.getDefault()): String {
        val pattern = if (locale.language == "zh") "yyyy年M月d日" else "MMM d, yyyy"
        return SimpleDateFormat(pattern, locale).format(Date(millis))
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.getDefault(), "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    data class DaysDisplay(
        val primaryText: String,
        val secondaryText: String,
        val isCountUp: Boolean,
        val isToday: Boolean,
        val dayDelta: Long
    )

    fun resolveDaysDisplay(
        resources: Resources,
        targetEpochDay: Long,
        @Suppress("UNUSED_PARAMETER") mode: DaysMode = DaysMode.AUTO,
        today: Long = todayEpochDay()
    ): DaysDisplay {
        val delta = targetEpochDay - today
        val dateStr = formatEpochDay(targetEpochDay)
        return when {
            delta == 0L -> DaysDisplay(
                primaryText = resources.getString(R.string.days_today),
                secondaryText = dateStr,
                isCountUp = false,
                isToday = true,
                dayDelta = 0L
            )
            delta > 0L -> DaysDisplay(
                primaryText = if (delta == 1L) resources.getString(R.string.days_remaining_one)
                else resources.getString(R.string.days_remaining_format, delta),
                secondaryText = resources.getString(R.string.days_until_label, dateStr),
                isCountUp = false,
                isToday = false,
                dayDelta = delta
            )
            else -> {
                val elapsed = -delta
                DaysDisplay(
                    primaryText = if (elapsed == 1L) resources.getString(R.string.days_elapsed_one)
                    else resources.getString(R.string.days_elapsed_format, elapsed),
                    secondaryText = resources.getString(R.string.days_since_label, dateStr),
                    isCountUp = true,
                    isToday = false,
                    dayDelta = elapsed
                )
            }
        }
    }
}
