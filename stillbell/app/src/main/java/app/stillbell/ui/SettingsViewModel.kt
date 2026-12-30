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
import app.stillbell.ui.look.LookId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(val look: LookId, val health: HealthStatus, val sharing: Boolean)

class SettingsViewModel(private val store: SettingsStore, private val health: HealthConnect) : ViewModel() {

    val permissions get() = health.permissions
    val installIntent get() = health.installIntent()

    private data class Access(val status: HealthStatus, val allowed: Boolean)

    private val access = MutableStateFlow<Access?>(null)

    val state: StateFlow<SettingsState?> = combine(store.settings, access) { settings, access ->
        access?.let { SettingsState(settings.look, it.status, sharing = settings.healthConnect && it.allowed) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(TimerViewModel.STOP_AFTER_MS), null)

    /** The permission can be taken away in system settings, so look again whenever the screen comes back. */
    fun refresh() {
        viewModelScope.launch { access.value = Access(health.status(), health.isAllowed()) }
    }

    fun setLook(look: LookId) {
        viewModelScope.launch { store.setLook(look) }
    }

    fun setSharing(on: Boolean) {
        viewModelScope.launch {
            store.setHealthConnect(on)
            access.value = Access(health.status(), health.isAllowed())
            health.sync()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app: Application = checkNotNull(this[APPLICATION_KEY])
                SettingsViewModel(app.graph.settings, app.graph.health)
            }
        }
    }
}
