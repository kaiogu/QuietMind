package app.stillbell.ui

import android.app.Application
import android.media.AudioManager
import androidx.core.content.getSystemService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.stillbell.core.SessionPlan
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.data.SettingsStore
import app.stillbell.data.Sit
import app.stillbell.data.SitDao
import app.stillbell.data.SitRecorder
import app.stillbell.graph
import app.stillbell.playback.RunningSit
import app.stillbell.playback.SitControls
import app.stillbell.ui.look.LookId
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What is on the main screen. */
sealed interface Stage {
    data class Home(val timer: TimerSettings, val streak: Streak, val mediaMuted: Boolean = false) : Stage
    data class Sitting(val sit: RunningSit) : Stage
    data class Finished(val sit: Sit, val streak: Streak) : Stage
}

data class MainState(val look: LookId, val stage: Stage)

class TimerViewModel(
    private val settings: SettingsStore,
    private val recorder: SitRecorder,
    private val controls: SitControls,
    sits: SitDao,
    clock: () -> Clock,
    private val isMediaMuted: () -> Boolean,
) : ViewModel() {

    private val streak = combine(sits.all(), today(clock)) { all, today -> Streak.of(all.map { it.day }, today) }

    private val muted = flow {
        while (true) {
            emit(isMediaMuted())
            delay(MUTED_POLL_MS)
        }
    }.distinctUntilChanged()

    /** The user has seen how the sit went, although its end bell may still be ringing. */
    private val seen = MutableStateFlow(false)

    /** The sit on screen. Once it is over the end bell rings out by itself, over whatever comes next. */
    private val sitting = combine(controls.running, seen) { sit, seen ->
        sit?.takeUnless {
            val overForMs = it.positionMs - it.plan.sitEndMs
            overForMs >= RECORDING_MS || (seen && overForMs >= 0)
        }
    }

    val state: StateFlow<MainState?> = combine(
        settings.settings, streak, sitting, recorder.finished, muted,
    ) { app, streak, running, finished, muted ->
        val stage = when {
            finished != null -> Stage.Finished(finished, streak)
            running != null -> Stage.Sitting(running)
            else -> Stage.Home(app.timer, streak, muted)
        }
        MainState(app.look, stage)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), null)

    fun update(change: (TimerSettings) -> TimerSettings) {
        viewModelScope.launch { settings.updateTimer(change) }
    }

    fun begin() {
        seen.value = false
        viewModelScope.launch { controls.start(SessionPlan.of(settings.settings.first().timer)) }
    }

    fun pause() {
        viewModelScope.launch { controls.pause() }
    }

    fun resume() {
        viewModelScope.launch { controls.resume() }
    }

    /** Ends the sit early, keeping what was sat or not. */
    fun end(sit: RunningSit, keep: Boolean) {
        viewModelScope.launch {
            if (keep) recorder.keep(sit.plan.satMs(sit.positionMs)) else recorder.discard()
            controls.stop()
        }
    }

    fun dismissFinished() {
        seen.value = true
        recorder.dismissFinished()
    }

    companion object {
        /** Survives a rotation without dropping the connection to the playback service. */
        const val STOP_AFTER_MS = 5_000L
        private const val MUTED_POLL_MS = 1_000L

        /** Longer than it takes to record a sit, so that the start screen never flashes up before the result. */
        private const val RECORDING_MS = 2_000L

        val Factory = viewModelFactory {
            initializer {
                val app: Application = checkNotNull(this[APPLICATION_KEY])
                val audio = checkNotNull(app.getSystemService<AudioManager>())
                val graph = app.graph
                TimerViewModel(
                    settings = graph.settings,
                    recorder = graph.recorder,
                    controls = graph.controls,
                    sits = graph.sits,
                    clock = { graph.clock },
                    isMediaMuted = {
                        audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 || graph.doNotDisturb.silencesBells()
                    },
                )
            }
        }
    }
}

/** The current date, again after every midnight. */
fun today(clock: () -> Clock): Flow<LocalDate> = flow {
    while (true) {
        val now = LocalDateTime.now(clock())
        emit(now.toLocalDate())
        delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1_000)
    }
}.distinctUntilChanged()
