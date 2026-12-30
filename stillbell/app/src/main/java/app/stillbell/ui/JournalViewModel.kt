package app.stillbell.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.stillbell.core.Streak
import app.stillbell.data.Sit
import app.stillbell.data.SitDao
import app.stillbell.graph
import app.stillbell.health.HealthConnect
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JournalState(
    val today: LocalDate,
    val streak: Streak,
    val totalMinutes: Long,
    val minutesByDay: Map<LocalDate, Int>,
    val sits: List<Sit>,
) {
    companion object {
        fun of(sits: List<Sit>, today: LocalDate) = JournalState(
            today = today,
            streak = Streak.of(sits.map { it.day }, today),
            totalMinutes = sits.sumOf { it.satMs } / 60_000,
            minutesByDay = sits.groupBy { it.day }.mapValues { (_, day) -> (day.sumOf { it.satMs } / 60_000).toInt() },
            sits = sits,
        )
    }
}

class JournalViewModel(
    private val dao: SitDao,
    private val health: HealthConnect,
    clock: () -> Clock,
) : ViewModel() {

    val state: StateFlow<JournalState?> = combine(dao.all(), today(clock), JournalState::of)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(TimerViewModel.STOP_AFTER_MS), null)

    fun delete(sit: Sit) {
        viewModelScope.launch {
            dao.delete(sit.id)
            health.delete(sit)
        }
    }

    fun restore(sit: Sit) {
        viewModelScope.launch {
            dao.upsert(sit.copy(inHealthConnect = false))
            health.sync()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app: Application = checkNotNull(this[APPLICATION_KEY])
                JournalViewModel(app.graph.sits, app.graph.health) { app.graph.clock }
            }
        }
    }
}
