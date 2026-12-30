package app.stillbell.core

/** Everything the user chooses before sitting down. A null bell means "no bell". */
data class TimerSettings(
    val minutes: Int = 20,
    val warmUpSeconds: Int = 10,
    /** Minutes between interval bells; 0 turns them off. */
    val intervalMinutes: Int = 0,
    val startBell: Bell? = Bell.LargeBowl,
    val intervalBell: Bell? = Bell.Chime,
    val endBell: Bell? = Bell.DeepGong,
) {
    /** The interval that this sit really has: none if its bell is off or the sit is over before the first one. */
    val activeInterval: Int get() = if (intervalBell != null && intervalMinutes < minutes) intervalMinutes else 0

    fun withMinutes(value: Int) = copy(minutes = value.coerceIn(MIN_MINUTES, MAX_MINUTES))

    fun bell(moment: Moment): Bell? = when (moment) {
        Moment.Start -> startBell
        Moment.Interval -> intervalBell
        Moment.End -> endBell
    }

    fun withBell(moment: Moment, bell: Bell?) = when (moment) {
        Moment.Start -> copy(startBell = bell)
        Moment.Interval -> copy(intervalBell = bell)
        Moment.End -> copy(endBell = bell)
    }

    companion object {
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 180
        val WARM_UP_CHOICES = listOf(0, 5, 10, 15, 30, 60, 120)
        val INTERVAL_CHOICES = listOf(0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60)
        val MINUTE_PRESETS = listOf(5, 10, 15, 20, 30, 45, 60)
    }
}

/** The three points in a sit that can each have their own bell. */
enum class Moment { Start, Interval, End }
