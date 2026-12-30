package app.stillbell

import app.stillbell.core.Bell
import app.stillbell.core.Moment
import app.stillbell.core.Segment
import app.stillbell.core.SessionPlan
import app.stillbell.core.TimerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPlanTest {
    private val lead = SessionPlan.LEAD_IN_MS

    private fun plan(minutes: Int, warmUp: Int = 0, interval: Int = 0) = SessionPlan.of(
        TimerSettings(minutes = minutes, warmUpSeconds = warmUp, intervalMinutes = interval),
    )

    @Test
    fun `bells ring at the start, at every interval and at the end`() {
        val plan = plan(minutes = 20, warmUp = 10, interval = 6)
        val start = lead + 10_000
        assertEquals(
            listOf(
                Moment.Start to start,
                Moment.Interval to start + 6 * 60_000,
                Moment.Interval to start + 12 * 60_000,
                Moment.Interval to start + 18 * 60_000,
                Moment.End to start + 20 * 60_000,
            ),
            plan.strikes.map { it.moment to it.atMs },
        )
    }

    @Test
    fun `an interval that falls on the end leaves the end to the end bell`() {
        val plan = plan(minutes = 20, interval = 5)
        assertEquals(3, plan.strikes.count { it.moment == Moment.Interval })
        assertEquals(1, plan.strikes.count { it.atMs == plan.sitEndMs })
    }

    @Test
    fun `an interval that does not fit in the sit counts as off, but is remembered`() {
        val timer = TimerSettings(minutes = 20, intervalMinutes = 10)
        assertEquals(10, timer.activeInterval)
        assertEquals(0, timer.withMinutes(10).activeInterval)
        assertEquals(10, timer.withMinutes(10).withMinutes(30).activeInterval)
        assertEquals(0, timer.copy(intervalBell = null).activeInterval)
    }

    @Test
    fun `segments put every bell exactly on its mark, for every setting the user can choose`() {
        for (minutes in 1..TimerSettings.MAX_MINUTES) {
            for (interval in TimerSettings.INTERVAL_CHOICES) {
                val plan = plan(minutes, warmUp = 5, interval = interval)
                var cursor = 0L
                val rings = buildList {
                    for (segment in plan.segments) {
                        if (segment is Segment.Ring) add(cursor to segment.bell)
                        cursor += segment.durationMs
                    }
                }
                assertEquals(plan.strikes.map { it.atMs to it.bell }, rings)
                assertEquals(plan.sitEndMs + Bell.DeepGong.durationMs, cursor)
            }
        }
    }

    @Test
    fun `without any bell the stream still lasts as long as the sit`() {
        val plan = SessionPlan(sitMs = 60_000, warmUpMs = 5_000)
        assertEquals(listOf(Segment.Silence(lead + 65_000)), plan.segments)
        assertEquals(plan.sitEndMs, plan.totalMs)
    }

    @Test
    fun `clock counts the warm-up first and then the sit, and holds still during the ring-out`() {
        val plan = plan(minutes = 10, warmUp = 30)
        assertEquals(30_000, plan.warmUpLeftMs(0))
        assertEquals(29_000, plan.warmUpLeftMs(lead + 1_000))
        assertEquals(0, plan(minutes = 10).warmUpLeftMs(0))
        assertEquals(0, plan.satMs(plan.sitStartMs))
        assertEquals(0, plan.warmUpLeftMs(plan.sitStartMs))
        assertEquals(4 * 60_000L, plan.satMs(plan.sitStartMs + 4 * 60_000))
        assertEquals(6 * 60_000L, plan.leftMs(plan.sitStartMs + 4 * 60_000))
        assertEquals(1f, plan.progress(plan.totalMs))
        assertEquals(0, plan.leftMs(plan.totalMs))
    }

    @Test
    fun `knows which bell is ringing`() {
        val plan = plan(minutes = 10)
        assertNull(plan.ringing(plan.sitStartMs - 1))
        assertEquals(Bell.LargeBowl, plan.ringing(plan.sitStartMs)?.bell)
        assertNull(plan.ringing(plan.sitStartMs + Bell.LargeBowl.durationMs))
        assertEquals(Bell.DeepGong, plan.ringing(plan.sitEndMs + 100)?.bell)
    }

    @Test
    fun `catches up with the clock during silence, but never over a bell or during one`() {
        val plan = plan(minutes = 10, interval = 5)
        val silence = plan.sitStartMs + 60_000
        val interval = plan.sitStartMs + 5 * 60_000
        assertNull(plan.catchUp(silence, silence + 300))
        assertNull(plan.catchUp(silence, silence - 5_000))
        assertEquals(silence + 4_000, plan.catchUp(silence, silence + 4_000))
        assertEquals(interval, plan.catchUp(interval - 2_000, interval + 9_000))
        assertNull(plan.catchUp(interval + 1_000, interval + 9_000))

        val silent = SessionPlan(sitMs = 60_000)
        assertEquals(silent.totalMs, silent.catchUp(50_000, 90_000))
    }

    @Test
    fun `survives the trip to the service and back`() {
        val plans = listOf(plan(20, 10, 5), SessionPlan(sitMs = 1, endBell = Bell.Tingsha), SessionPlan(sitMs = 60_000))
        plans.forEach { assertEquals(it, SessionPlan.decode(it.encode())) }
        listOf("", "1|2", "1|x|0|0|||", "2|60000|0|0|||", "1|0|0|0|||").forEach { assertNull(SessionPlan.decode(it)) }
    }

    @Test
    fun `no bell can still be ringing when the next one is due`() {
        val shortestGap = 60
        assertTrue(Bell.entries.all { it.seconds < shortestGap })
    }
}
