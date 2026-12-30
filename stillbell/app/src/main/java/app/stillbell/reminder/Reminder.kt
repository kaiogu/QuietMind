package app.stillbell.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import app.stillbell.MainActivity
import app.stillbell.R
import app.stillbell.core.Streak
import app.stillbell.data.SettingsStore
import app.stillbell.data.SitDao
import app.stillbell.data.SitRecorder
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One notification a day, at the time the user chose, on days without a sit so far. */
class Reminder(
    private val context: Context,
    private val sits: SitDao,
    private val recorder: SitRecorder,
    private val settings: SettingsStore,
    private val clock: () -> Clock,
) {
    private val alarms = checkNotNull(context.getSystemService<AlarmManager>())
    private val notifications = NotificationManagerCompat.from(context)

    /** Whether the system would show the reminder. Notifications can be off for the app or just for this channel. */
    fun isAllowed(): Boolean = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Runs for as long as the app does. Starting it also sets the alarm again after a reboot or an update. */
    suspend fun followSettings() {
        settings.settings.map { it.reminder to it.reminderTime }.distinctUntilChanged().collect { schedule() }
    }

    /**
     * Sets the alarm for the next reminder. Alarms to the minute need a permission meant for alarm clocks and
     * calendars, so there are two: one within ten minutes, the least Android allows, which a phone in deep sleep holds
     * back, and one that gets through to a sleeping phone, but up to an hour late. The first to go off resets both.
     */
    suspend fun schedule() {
        val settings = settings.settings.first()
        val alarm = AlarmReceiver.intent(context, AlarmReceiver.REMIND)
        val deepSleepAlarm = AlarmReceiver.intent(context, AlarmReceiver.REMIND_IN_DEEP_SLEEP)
        if (settings.reminder) {
            val at = nextReminder(settings.reminderTime, ZonedDateTime.now(clock())).toInstant().toEpochMilli()
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, alarm)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, deepSleepAlarm)
        } else {
            alarms.cancel(alarm)
            alarms.cancel(deepSleepAlarm)
            dismiss()
        }
    }

    /** The alarm went off. */
    suspend fun ring() {
        schedule()
        if (!settings.settings.first().reminder || !isAllowed() || recorder.isRunning()) return
        val now = ZonedDateTime.now(clock())
        val streak = Streak.of(sits.all().first().map { it.day }, now.toLocalDate())
        if (streak.satToday) return
        try {
            notifications.notify(NOTIFICATION, notification(streak, now))
        } catch (_: SecurityException) {
            // Notifications were switched off in this very moment.
        }
    }

    fun dismiss() = notifications.cancel(NOTIFICATION)

    private fun notification(streak: Streak, now: ZonedDateTime): Notification {
        checkNotNull(context.getSystemService<NotificationManager>()).createNotificationChannel(
            NotificationChannel(
                CHANNEL, context.getString(R.string.reminder), NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (streak.current == 0) {
            context.getString(R.string.reminder_text)
        } else {
            context.resources.getQuantityString(R.plurals.reminder_text_streak, streak.current, streak.current)
        }
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bowl)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            // Both alarms can go off together.
            .setOnlyAlertOnce(true)
            // Yesterday's reminder is of no use to anyone.
            .setTimeoutAfter(Duration.between(now, midnight).toMillis())
            .build()
    }

    private companion object {
        const val CHANNEL = "reminder"
        const val WINDOW_MS = 10 * 60_000L

        // The playback notification uses 1001.
        const val NOTIFICATION = 1
    }
}

/** The next time the clock shows [time]. When the clocks go forward over it, that is the hour after. */
fun nextReminder(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}
