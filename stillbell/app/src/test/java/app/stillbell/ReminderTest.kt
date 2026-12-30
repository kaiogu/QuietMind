package app.stillbell

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.core.content.getSystemService
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.stillbell.core.SessionPlan
import app.stillbell.data.SettingsStore
import app.stillbell.data.SitRecorder
import app.stillbell.reminder.Reminder
import app.stillbell.reminder.nextReminder
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ReminderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication()
    private val notifications = checkNotNull(app.getSystemService<NotificationManager>())
    private val alarms = shadowOf(app.getSystemService<AlarmManager>())
    private val berlin = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2027, 1, 10)
    private val sits = FakeSitDao(listOf(sit(today.minusDays(1), 20), sit(today.minusDays(2), 20)))
    private var clock = Clock.fixed(today.atTime(7, 30, 1).atZone(berlin).toInstant(), berlin)
    private lateinit var settings: SettingsStore
    private lateinit var recorder: SitRecorder

    private fun TestScope.reminder(): Reminder {
        fun store(name: String) =
            PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("$name.preferences_pb") }
        settings = SettingsStore(store("settings"))
        recorder = SitRecorder(store("running"), sits, { clock })
        return Reminder(app, sits, recorder, settings) { clock }
    }

    private fun shown() = notifications.activeNotifications.map {
        it.notification.extras.getString(Notification.EXTRA_TEXT)
    }

    /** There are two alarms, one of them for a phone in deep sleep, and both are for the same time. */
    private fun nextAlarm(): ZonedDateTime? {
        val times = alarms.scheduledAlarms.map { it.triggerAtMs }
        assertEquals(if (times.isEmpty()) 0 else 2, times.size)
        return times.distinct().singleOrNull()?.let { Instant.ofEpochMilli(it).atZone(berlin) }
    }

    @Test
    fun `rings, mentions the streak and is set for tomorrow`() = runTest {
        val reminder = reminder()
        settings.setReminder(true)
        reminder.ring()
        reminder.ring()
        assertEquals(listOf("2 days in a row so far."), shown())
        assertEquals(today.plusDays(1).atTime(7, 30).atZone(berlin), nextAlarm())
    }

    @Test
    fun `stays silent after a sit today, but comes back tomorrow`() = runTest {
        val reminder = reminder()
        settings.setReminder(true)
        sits.upsert(sit(today, 10, hour = 6))
        reminder.ring()
        assertEquals(emptyList<String>(), shown())
        assertEquals(today.plusDays(1).atTime(7, 30).atZone(berlin), nextAlarm())
    }

    @Test
    fun `never interrupts a sit`() = runTest {
        val reminder = reminder()
        settings.setReminder(true)
        recorder.begin(SessionPlan(sitMs = 60_000))
        reminder.ring()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun `follows the chosen time, and off is off`() = runTest {
        val reminder = reminder()
        reminder.schedule()
        assertNull(nextAlarm())
        settings.setReminder(true)
        settings.setReminderTime(LocalTime.of(21, 5))
        reminder.schedule()
        assertEquals(today.atTime(21, 5).atZone(berlin), nextAlarm())
        reminder.ring()
        settings.setReminder(false)
        reminder.schedule()
        assertNull(nextAlarm())
        assertEquals("the one on screen goes too", emptyList<String>(), shown())
    }

    @Test
    fun `knows when the system would not show it`() = runTest {
        val reminder = reminder()
        shadowOf(notifications).setNotificationsEnabled(false)
        assertFalse(reminder.isAllowed())
        settings.setReminder(true)
        reminder.ring()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun `next reminder, also when the clocks change`() {
        fun next(at: LocalTime, now: String) = nextReminder(at, ZonedDateTime.parse(now)).toString()
        val half2 = LocalTime.of(2, 30)
        val berlin = "[Europe/Berlin]"
        assertEquals("2027-01-10T02:30+01:00$berlin", next(half2, "2027-01-10T02:29:59+01:00$berlin"))
        assertEquals("2027-01-11T02:30+01:00$berlin", next(half2, "2027-01-10T02:30+01:00$berlin"))
        // Half past two does not exist on 28 March and exists twice on 31 October.
        assertEquals("2027-03-28T03:30+02:00$berlin", next(half2, "2027-03-27T12:00+01:00$berlin"))
        assertEquals("2027-03-29T02:30+02:00$berlin", next(half2, "2027-03-28T03:30+02:00$berlin"))
        assertEquals("2027-10-31T02:30+02:00$berlin", next(half2, "2027-10-30T12:00+02:00$berlin"))
        assertEquals("2027-11-01T02:30+01:00$berlin", next(half2, "2027-10-31T02:30+02:00$berlin"))
    }
}
