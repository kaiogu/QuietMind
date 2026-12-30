package app.stillbell

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import app.stillbell.core.Bell
import app.stillbell.core.SessionPlan
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.health.HealthStatus
import app.stillbell.playback.RunningSit
import app.stillbell.ui.DndAccess
import app.stillbell.ui.JournalScreen
import app.stillbell.ui.JournalState
import app.stillbell.ui.SettingsScreen
import app.stillbell.ui.SettingsState
import app.stillbell.ui.TimerSheetContent
import app.stillbell.ui.look.HomeActions
import app.stillbell.ui.look.LookId
import app.stillbell.ui.look.Page
import app.stillbell.ui.look.SittingActions
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of every look. Record with recordRoborazziDebug, compare with verifyRoborazziDebug. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = PHONE)
class ScreenshotTest(private val look: LookId) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val timer = TimerSettings(minutes = 20, warmUpSeconds = 10, intervalMinutes = 5)
    private val today = LocalDate.of(2027, 1, 20)

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            look.look.Theme { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage(
            "src/test/screenshots/${look.id}_$name.png",
            RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
    }

    private fun sitting(minutes: Double, paused: Boolean = false) = SessionPlan.of(timer).let {
        RunningSit(it, it.sitStartMs + (minutes * 60_000).toLong(), paused)
    }

    @Test
    fun home() = shoot("home") { look.look.Home(timer, Streak(12, 31, false), HomeActions()) }

    @Test
    fun sitting() = shoot("sitting") { look.look.Sitting(sitting(11.7), SittingActions()) }

    @Test
    fun finished() = shoot("finished") { look.look.Finished(sit(today, 20), Streak(13, 31, true)) { } }

    @Test
    fun journal() = shoot("journal") {
        val days = (0..12).map { sit(today.minusDays(it.toLong()), 10 + it * 7 % 35) } +
            (16..40 step 3).map { sit(today.minusDays(it.toLong()), 20) }
        JournalScreen(JournalState.of(days, today), {}, {}, {})
    }

    @Test
    @Config(qualifiers = TALL)
    fun settings() = shoot("settings") {
        val state = SettingsState(
            look, HealthStatus.Ready, sharing = true,
            doNotDisturb = true, DndAccess.Allowed, reminder = true, LocalTime.of(7, 30),
        )
        SettingsScreen(state, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun bells() = shoot("sheet_bells") {
        TimerSheetContent(Page.Interval, timer.copy(intervalBell = Bell.SmallBowl), {}, {})
    }

    @Test
    fun minutes() = shoot("sheet_minutes") { TimerSheetContent(Page.Minutes, timer, {}, {}) }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun landscape() = shoot("home_landscape") {
        look.look.Home(timer.copy(minutes = 75), Streak(1, 31, true), HomeActions())
    }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("sitting_tablet") { look.look.Sitting(sitting(4.0, paused = true), SittingActions()) }

    @Test
    @Config(qualifiers = SMALL)
    fun largeText() {
        RuntimeEnvironment.setFontScale(1.8f)
        shoot("home_large_text") { look.look.Home(timer, Streak(12, 31, false), HomeActions()) }
    }

    @Test
    @Config(qualifiers = "+night")
    fun night() = shoot("home_night") { look.look.Home(timer, Streak(), HomeActions()) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = LookId.entries.map { arrayOf(it) }
    }
}

private const val PHONE = "w411dp-h891dp-420dpi"
private const val TALL = "w411dp-h1280dp-420dpi"
private const val LANDSCAPE = "w780dp-h360dp-land-320dpi"
private const val TABLET = "w800dp-h1280dp-240dpi"
private const val SMALL = "w360dp-h640dp-320dpi"
