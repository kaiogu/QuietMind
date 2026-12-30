package app.stillbell

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.stillbell.core.SessionPlan
import app.stillbell.data.Sit
import app.stillbell.data.SitRecorder
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SitRecorderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dao = FakeSitDao()
    private val plan = SessionPlan(sitMs = 20 * MINUTE)

    // Half past eleven at night in Berlin: still the 28th there, already evening in UTC.
    private var clock = Clock.fixed(Instant.parse("2027-02-28T22:30:00Z"), ZoneId.of("Europe/Berlin"))

    private fun TestScope.recorder() = SitRecorder(
        checkpoint = PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("s.preferences_pb") },
        dao = dao,
        clock = { clock },
    )

    private suspend fun recorded(): List<Sit> = dao.all().first()

    @Test
    fun `a full sit counts for the local day it began on`() = runTest {
        val recorder = recorder()
        recorder.begin(plan)
        clock = Clock.offset(clock, java.time.Duration.ofMinutes(20))
        recorder.complete(plan.sitMs)
        val sit = recorded().single()
        assertEquals(LocalDate.of(2027, 2, 28), sit.day)
        assertEquals(20 * MINUTE, sit.satMs)
        assertEquals(sit, recorder.finished.value)
    }

    @Test
    fun `is recorded once, however often the end is reported`() = runTest {
        val recorder = recorder()
        recorder.begin(plan)
        recorder.complete(plan.sitMs)
        assertNull(recorder.complete(plan.sitMs))
        recorder.recover()
        assertEquals(1, recorded().size)
    }

    @Test
    fun `a sit cut off by a crash is recovered from the last checkpoint`() = runTest {
        val recorder = recorder()
        recorder.begin(plan)
        recorder.progress(7 * MINUTE)
        recorder.recover()
        assertEquals(7 * MINUTE, recorded().single().satMs)
        assertNull("nobody is waiting for a summary", recorder.finished.value)
    }

    @Test
    fun `false starts and discarded sits leave no trace`() = runTest {
        val recorder = recorder()
        recorder.begin(plan)
        assertNull(recorder.keep(30_000))
        recorder.begin(plan)
        recorder.discard()
        recorder.progress(5 * MINUTE)
        recorder.recover()
        assertEquals(emptyList<Sit>(), recorded())
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
