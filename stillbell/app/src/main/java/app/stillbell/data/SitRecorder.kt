package app.stillbell.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.stillbell.core.SessionPlan
import java.time.Clock
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Turns a running session into a recorded [Sit], exactly once.
 *
 * Progress is checkpointed to disk while the sit runs. If the phone reboots or the system kills the app
 * half way, [recover] still records the part that was sat, so nobody loses a streak to a crash.
 */
class SitRecorder(
    private val checkpoint: DataStore<Preferences>,
    private val dao: SitDao,
    /** Asked each time, because the time zone can change while the app is alive. */
    private val clock: () -> Clock,
    private val afterRecording: () -> Unit = {},
) {
    private val lock = Mutex()
    private val _finished = MutableStateFlow<Sit?>(null)

    /** The sit that has just ended, until the user has seen it. */
    val finished: StateFlow<Sit?> = _finished.asStateFlow()

    fun dismissFinished() {
        _finished.value = null
    }

    /** Called when the start bell rings. */
    suspend fun begin(plan: SessionPlan) = lock.withLock {
        _finished.value = null
        val clock = clock()
        val now = Instant.now(clock)
        checkpoint.edit {
            it[ID] = UUID.randomUUID().toString()
            it[START] = now.toEpochMilli()
            it[OFFSET] = clock.zone.rules.getOffset(now).totalSeconds
            it[PLANNED] = plan.sitMs
            it[SAT] = 0
        }
        Unit
    }

    suspend fun isRunning(): Boolean = lock.withLock { ID in checkpoint.data.first() }

    suspend fun progress(satMs: Long) = lock.withLock {
        checkpoint.edit { if (ID in it) it[SAT] = satMs }
        Unit
    }

    /** The end bell has rung. */
    suspend fun complete(satMs: Long): Sit? = record(satMs)?.also { _finished.value = it }

    /** The user stopped early and wants to keep the time they sat. */
    suspend fun keep(satMs: Long): Sit? = record(satMs)?.also { _finished.value = it }

    suspend fun discard() = lock.withLock {
        checkpoint.edit { it.clear() }
        Unit
    }

    /** Records a sit that was cut off by a crash or reboot. Call only when no session is running. */
    suspend fun recover() {
        record(null)
    }

    private suspend fun record(satMs: Long?): Sit? = lock.withLock {
        val prefs = checkpoint.data.first()
        val id = prefs[ID] ?: return@withLock null
        val start = prefs[START] ?: 0
        val offset = prefs[OFFSET] ?: 0
        val planned = prefs[PLANNED] ?: 0
        val sat = (satMs ?: prefs[SAT] ?: 0).coerceAtMost(planned)
        val sit = Sit(
            id = id,
            startEpochMs = start,
            zoneOffsetSeconds = offset,
            epochDay = Math.floorDiv(start / 1000 + offset, SECONDS_PER_DAY),
            satMs = sat,
            plannedMs = planned,
        ).takeIf { sat >= MIN_RECORDED_MS }
        if (sit != null) dao.upsert(sit)
        checkpoint.edit { it.clear() }
        if (sit != null) afterRecording()
        sit
    }

    companion object {
        /** Anything shorter is a false start, not a sit. */
        const val MIN_RECORDED_MS = 60_000L
        private const val SECONDS_PER_DAY = 86_400L
        private val ID = stringPreferencesKey("id")
        private val START = longPreferencesKey("start")
        private val OFFSET = intPreferencesKey("offset")
        private val PLANNED = longPreferencesKey("planned")
        private val SAT = longPreferencesKey("sat")
    }
}
