package app.stillbell

import app.stillbell.core.SessionPlan
import app.stillbell.data.Sit
import app.stillbell.data.SitDao
import app.stillbell.playback.RunningSit
import app.stillbell.playback.SitControls
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSitDao(initial: List<Sit> = emptyList()) : SitDao {
    private val rows = MutableStateFlow(initial)
    override fun all(): Flow<List<Sit>> = rows
    override suspend fun notInHealthConnect() = rows.value.filter { !it.inHealthConnect }
    override suspend fun upsert(sit: Sit) = rows.update { all -> all.filter { it.id != sit.id } + sit }
    override suspend fun markInHealthConnect(ids: List<String>, value: Boolean) =
        rows.update { all -> all.map { if (it.id in ids) it.copy(inHealthConnect = value) else it } }
    override suspend fun delete(id: String) = rows.update { all -> all.filter { it.id != id } }
}

class FakeControls : SitControls {
    override val running = MutableStateFlow<RunningSit?>(null)
    override suspend fun start(plan: SessionPlan) {
        running.value = RunningSit(plan, 0, paused = false)
    }
    override suspend fun pause() = running.update { it?.copy(paused = true) }
    override suspend fun resume() = running.update { it?.copy(paused = false) }
    override suspend fun stop() {
        running.value = null
    }
}

fun sit(day: LocalDate, minutes: Int, hour: Int = 7) = Sit(
    id = "$day-$hour",
    startEpochMs = day.atTime(hour, 12).toInstant(java.time.ZoneOffset.UTC).toEpochMilli(),
    zoneOffsetSeconds = 0,
    epochDay = day.toEpochDay(),
    satMs = minutes * 60_000L,
    plannedMs = minutes * 60_000L,
)
