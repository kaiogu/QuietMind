package app.stillbell.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.stillbell.core.Bell
import app.stillbell.core.TimerSettings
import app.stillbell.ui.look.LookId
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class AppSettings(
    val timer: TimerSettings = TimerSettings(),
    val look: LookId = LookId.Ink,
    val healthConnect: Boolean = false,
    val doNotDisturb: Boolean = false,
    val reminder: Boolean = false,
    val reminderTime: LocalTime = LocalTime.of(7, 30),
)

class SettingsStore(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)
        .distinctUntilChanged()

    suspend fun updateTimer(change: (TimerSettings) -> TimerSettings) {
        store.edit { prefs ->
            val timer = change(read(prefs).timer)
            prefs[MINUTES] = timer.minutes
            prefs[WARM_UP] = timer.warmUpSeconds
            prefs[INTERVAL] = timer.intervalMinutes
            prefs[START_BELL] = timer.startBell?.id ?: NO_BELL
            prefs[INTERVAL_BELL] = timer.intervalBell?.id ?: NO_BELL
            prefs[END_BELL] = timer.endBell?.id ?: NO_BELL
        }
    }

    suspend fun setLook(look: LookId) {
        store.edit { it[LOOK] = look.id }
    }

    suspend fun setHealthConnect(on: Boolean) {
        store.edit { it[HEALTH_CONNECT] = on }
    }

    suspend fun setDoNotDisturb(on: Boolean) {
        store.edit { it[DO_NOT_DISTURB] = on }
    }

    suspend fun setReminder(on: Boolean) {
        store.edit { it[REMINDER] = on }
    }

    suspend fun setReminderTime(time: LocalTime) {
        store.edit { it[REMINDER_MINUTE] = time.toSecondOfDay() / 60 }
    }

    private fun read(prefs: Preferences): AppSettings {
        val fallback = TimerSettings()
        fun bell(key: Preferences.Key<String>, default: Bell?) = when (val id = prefs[key]) {
            null -> default
            NO_BELL -> null
            else -> Bell.of(id) ?: default
        }
        return AppSettings(
            timer = TimerSettings(
                minutes = (prefs[MINUTES] ?: fallback.minutes)
                    .coerceIn(TimerSettings.MIN_MINUTES, TimerSettings.MAX_MINUTES),
                warmUpSeconds = (prefs[WARM_UP] ?: fallback.warmUpSeconds).coerceAtLeast(0),
                intervalMinutes = (prefs[INTERVAL] ?: fallback.intervalMinutes).coerceAtLeast(0),
                startBell = bell(START_BELL, fallback.startBell),
                intervalBell = bell(INTERVAL_BELL, fallback.intervalBell),
                endBell = bell(END_BELL, fallback.endBell),
            ),
            look = LookId.of(prefs[LOOK]),
            healthConnect = prefs[HEALTH_CONNECT] ?: false,
            doNotDisturb = prefs[DO_NOT_DISTURB] ?: false,
            reminder = prefs[REMINDER] ?: false,
            reminderTime = prefs[REMINDER_MINUTE]?.let { LocalTime.ofSecondOfDay(it * 60L) }
                ?: AppSettings().reminderTime,
        )
    }

    private companion object {
        const val NO_BELL = "none"
        val MINUTES = intPreferencesKey("minutes")
        val WARM_UP = intPreferencesKey("warm_up_seconds")
        val INTERVAL = intPreferencesKey("interval_minutes")
        val START_BELL = stringPreferencesKey("start_bell")
        val INTERVAL_BELL = stringPreferencesKey("interval_bell")
        val END_BELL = stringPreferencesKey("end_bell")
        val LOOK = stringPreferencesKey("look")
        val HEALTH_CONNECT = booleanPreferencesKey("health_connect")
        val DO_NOT_DISTURB = booleanPreferencesKey("do_not_disturb")
        val REMINDER = booleanPreferencesKey("reminder")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
    }
}
