package app.stillbell

import app.stillbell.core.Streak
import app.stillbell.ui.monthGrid
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {
    private val today = LocalDate.of(2027, 3, 1)
    private fun streak(vararg daysAgo: Long) = Streak.of(daysAgo.map { today.minusDays(it) }, today)

    @Test
    fun `nothing yet`() = assertEquals(Streak(0, 0, false), streak())

    @Test
    fun `counts back from today, over a month boundary`() = assertEquals(Streak(3, 3, true), streak(0, 1, 2))

    @Test
    fun `not having sat yet today does not break it`() = assertEquals(Streak(2, 2, false), streak(1, 2))

    @Test
    fun `a missed day does`() = assertEquals(Streak(0, 3, false), streak(2, 3, 4))

    @Test
    fun `remembers the best run`() = assertEquals(Streak(1, 4, true), streak(0, 2, 5, 6, 7, 8))

    @Test
    fun `two sits on one day are one day`() = assertEquals(Streak(1, 1, true), streak(0, 0, 0))

    @Test
    fun `flying west over the date line keeps it alive`() = assertEquals(Streak(2, 2, true), streak(-1, 0))

    @Test
    fun `month grid has whole weeks and every day once`() {
        for (first in DayOfWeek.entries) {
            for (month in 1..12) {
                val ym = YearMonth.of(2027, month)
                val weeks = monthGrid(ym, first)
                assertEquals(setOf(7), weeks.map { it.size }.toSet())
                assertEquals((1..ym.lengthOfMonth()).map(ym::atDay), weeks.flatten().filterNotNull())
                weeks.forEach { week ->
                    week.forEachIndexed { i, day -> if (day != null) assertEquals(first.plus(i.toLong()), day.dayOfWeek) }
                }
            }
        }
    }
}
