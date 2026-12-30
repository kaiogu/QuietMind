package app.stillbell.core

import java.time.LocalDate

/**
 * @property current days in a row up to today. Not having sat yet today does not break it; a missed day does.
 * @property best the longest run ever.
 */
data class Streak(val current: Int = 0, val best: Int = 0, val satToday: Boolean = false) {
    companion object {
        fun of(days: Collection<LocalDate>, today: LocalDate): Streak {
            val sorted = days.toSortedSet().toList()
            if (sorted.isEmpty()) return Streak()

            var run = 0
            var best = 0
            var previous: LocalDate? = null
            for (day in sorted) {
                run = if (previous?.plusDays(1) == day) run + 1 else 1
                best = maxOf(best, run)
                previous = day
            }
            // The last day can lie after today when the user has just flown west over the date line.
            val alive = !sorted.last().isBefore(today.minusDays(1))
            return Streak(current = if (alive) run else 0, best = best, satToday = !sorted.last().isBefore(today))
        }
    }
}
