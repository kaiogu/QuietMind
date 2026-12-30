package app.stillbell.ui.look

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import app.stillbell.R
import app.stillbell.core.Moment
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.data.Sit
import app.stillbell.playback.RunningSit
import app.stillbell.ui.look.horizon.HorizonLook
import app.stillbell.ui.look.ink.InkLook
import app.stillbell.ui.look.mala.MalaLook

/** [id] is stored in settings, so never change one. */
enum class LookId(val id: String, @param:StringRes val label: Int, @param:StringRes val about: Int) {
    Ink("ink", R.string.look_ink, R.string.look_ink_about),
    Horizon("horizon", R.string.look_horizon, R.string.look_horizon_about),
    Mala("mala", R.string.look_mala, R.string.look_mala_about);

    val look: Look
        get() = when (this) {
            Ink -> InkLook
            Horizon -> HorizonLook
            Mala -> MalaLook
        }

    companion object {
        fun of(id: String?): LookId = entries.find { it.id == id } ?: Ink
    }
}

/** A complete front end: its own theme and its own version of the three screens that matter. */
interface Look {
    @Composable
    fun Theme(content: @Composable () -> Unit)

    @Composable
    fun Home(timer: TimerSettings, streak: Streak, actions: HomeActions)

    @Composable
    fun Sitting(sit: RunningSit, actions: SittingActions)

    @Composable
    fun Finished(sit: Sit, streak: Streak, onDone: () -> Unit)
}

/** One page of the timer sheet. */
enum class Page { Overview, Minutes, WarmUp, StartBell, Interval, EndBell }

val Moment.page: Page
    get() = when (this) {
        Moment.Start -> Page.StartBell
        Moment.Interval -> Page.Interval
        Moment.End -> Page.EndBell
    }

class HomeActions(
    val setMinutes: (Int) -> Unit = {},
    val open: (Page) -> Unit = {},
    val begin: () -> Unit = {},
    val openJournal: () -> Unit = {},
    val openSettings: () -> Unit = {},
)

class SittingActions(
    val pause: () -> Unit = {},
    val resume: () -> Unit = {},
    val end: () -> Unit = {},
)
