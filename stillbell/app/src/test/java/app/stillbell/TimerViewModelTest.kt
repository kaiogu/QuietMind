package app.stillbell

import androidx.compose.ui.geometry.Offset
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import app.stillbell.core.Bell
import app.stillbell.core.TimerSettings
import app.stillbell.data.SettingsStore
import app.stillbell.data.SitRecorder
import app.stillbell.ui.MainState
import app.stillbell.ui.Stage
import app.stillbell.ui.TimerViewModel
import app.stillbell.ui.look.LookId
import app.stillbell.ui.look.horizon.altitude
import app.stillbell.ui.look.horizon.minutesAt
import app.stillbell.ui.look.mala.beadAt
import app.stillbell.ui.minutesToSlider
import app.stillbell.ui.sliderToMinutes
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.of(2027, 1, 10)
    private val clock = Clock.fixed(Instant.parse("2027-01-10T07:00:00Z"), ZoneOffset.UTC)
    private val dao = FakeSitDao(listOf(sit(today.minusDays(1), 20), sit(today.minusDays(2), 20)))
    private val controls = FakeControls()
    private lateinit var settings: SettingsStore
    private lateinit var recorder: SitRecorder

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.model(): TimerViewModel {
        fun store(name: String) =
            PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("$name.preferences_pb") }
        settings = SettingsStore(store("settings"))
        recorder = SitRecorder(store("running"), dao, { clock })
        return TimerViewModel(settings, recorder, controls, dao, { clock }, isMediaMuted = { false })
    }

    private suspend inline fun <reified T : Stage> ReceiveTurbine<MainState?>.awaitStage(): T {
        while (true) (awaitItem()?.stage as? T)?.let { return it }
    }

    @Test
    fun `sitting through to the end extends the streak`() = runTest {
        val model = model()
        model.state.test {
            assertEquals(2, awaitStage<Stage.Home>().streak.current)
            model.begin()
            val sit = awaitStage<Stage.Sitting>().sit
            recorder.begin(sit.plan)
            recorder.complete(sit.plan.sitMs)
            controls.stop()
            var finished = awaitStage<Stage.Finished>()
            while (finished.streak.current < 3) finished = awaitStage()
            assertEquals(20 * 60_000L, finished.sit.satMs)
            model.dismissFinished()
            assertTrue(awaitStage<Stage.Home>().streak.satToday)
        }
    }

    @Test
    fun `done leads back to the start while the end bell is still ringing`() = runTest {
        val model = model()
        model.state.test {
            awaitStage<Stage.Home>()
            model.begin()
            val sit = awaitStage<Stage.Sitting>().sit
            recorder.begin(sit.plan)
            controls.running.value = sit.copy(positionMs = sit.plan.sitEndMs)
            recorder.complete(sit.plan.sitMs)
            awaitStage<Stage.Finished>()
            controls.running.value = sit.copy(positionMs = sit.plan.sitEndMs + 1_000)
            model.dismissFinished()
            awaitStage<Stage.Home>()

            model.begin()
            awaitStage<Stage.Sitting>()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ending early keeps or drops the time sat`() = runTest {
        val model = model()
        model.state.test {
            awaitStage<Stage.Home>()
            model.begin()
            val sit = awaitStage<Stage.Sitting>().sit.let { it.copy(positionMs = it.plan.sitStartMs + 6 * 60_000) }
            recorder.begin(sit.plan)
            model.end(sit, keep = true)
            assertEquals(6 * 60_000L, awaitStage<Stage.Finished>().sit.satMs)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3, dao.all().first().size)
    }

    @Test
    fun `settings survive, including the choice of no bell`() = runTest {
        model()
        settings.updateTimer { TimerSettings(45, 0, 15, startBell = null, intervalBell = Bell.Tingsha, endBell = Bell.WarmGong) }
        settings.setLook(LookId.Mala)
        val stored = settings.settings.first()
        assertEquals(TimerSettings(45, 0, 15, null, Bell.Tingsha, Bell.WarmGong), stored.timer)
        assertEquals(LookId.Mala, stored.look)
    }

    @Test
    fun `every way of setting the minutes can reach them and stays in range`() {
        for (minutes in 1..60) {
            assertEquals(minutes, sliderToMinutes(minutesToSlider(minutes)))
            assertEquals(minutes, minutesAt(altitude(minutes.toFloat())))
        }
        for (minutes in 65..180 step 5) {
            assertEquals(minutes, sliderToMinutes(minutesToSlider(minutes)))
            assertEquals(minutes, minutesAt(altitude(minutes.toFloat())))
        }
        for (bead in 0..59) {
            val angle = 2 * PI * (bead + 1.5) / 62
            assertEquals(bead, beadAt(Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * 100f, ring = 100f))
        }
        assertNull(beadAt(Offset(0f, -100f), ring = 100f))
        assertNull(beadAt(Offset(10f, 10f), ring = 100f))
        assertEquals(1, minutesAt(-1f))
        assertEquals(180, minutesAt(2f))
        assertEquals(180, sliderToMinutes(1f))
    }
}
