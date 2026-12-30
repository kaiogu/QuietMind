package app.stillbell.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.stillbell.data.SettingsStore
import app.stillbell.graph
import app.stillbell.health.HealthConnect
import app.stillbell.health.HealthStatus
import app.stillbell.playback.DoNotDisturb
import app.stillbell.reminder.Reminder
import app.stillbell.ui.look.LookId
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Every switch shows what really happens: it is on only while the system also allows it. */
data class SettingsState(
    val look: LookId,
    val health: HealthStatus,
    val sharing: Boolean,
    val doNotDisturb: Boolean,
    val doNotDisturbAccess: DndAccess,
    val reminder: Boolean,
    val reminderTime: LocalTime,
)

enum class DndAccess { Unsupported, NotYet, Allowed }

class SettingsViewModel(
    private val store: SettingsStore,
    private val health: HealthConnect,
    private val doNotDisturb: DoNotDisturb,
    private val daily: Reminder,
) : ViewModel() {

    val permissions get() = health.permissions
    val installIntent get() = health.installIntent()
    val mayNotify get() = daily.isAllowed()

    private data class Access(
        val status: HealthStatus,
        val health: Boolean,
        val doNotDisturb: DndAccess,
        val notifications: Boolean,
    )

    private val access = MutableStateFlow<Access?>(null)

    val state: StateFlow<SettingsState?> = combine(store.settings, access) { settings, access ->
        access?.let {
            SettingsState(
                look = settings.look,
                health = it.status,
                sharing = settings.healthConnect && it.health,
                doNotDisturb = settings.doNotDisturb && it.doNotDisturb == DndAccess.Allowed,
                doNotDisturbAccess = it.doNotDisturb,
                reminder = settings.reminder && it.notifications,
                reminderTime = settings.reminderTime,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(TimerViewModel.STOP_AFTER_MS), null)

    /** Permissions can change in the system settings, so look again whenever the screen comes back. */
    fun refresh() {
        viewModelScope.launch { checkAccess() }
    }

    private suspend fun checkAccess() {
        access.value = Access(
            status = health.status(),
            health = health.isAllowed(),
            doNotDisturb = when {
                !doNotDisturb.isSupported -> DndAccess.Unsupported
                doNotDisturb.isAllowed() -> DndAccess.Allowed
                else -> DndAccess.NotYet
            },
            notifications = daily.isAllowed(),
        )
    }

    fun setLook(look: LookId) {
        viewModelScope.launch { store.setLook(look) }
    }

    fun setSharing(on: Boolean) {
        viewModelScope.launch {
            store.setHealthConnect(on)
            checkAccess()
            health.sync()
        }
    }

    fun setDoNotDisturb(on: Boolean) {
        viewModelScope.launch { store.setDoNotDisturb(on) }
    }

    fun setReminder(on: Boolean) {
        viewModelScope.launch { store.setReminder(on) }
    }

    fun setReminderTime(time: LocalTime) {
        viewModelScope.launch { store.setReminderTime(time) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app: Application = checkNotNull(this[APPLICATION_KEY])
                val graph = app.graph
                SettingsViewModel(graph.settings, graph.health, graph.doNotDisturb, graph.reminder)
            }
        }
    }
}
