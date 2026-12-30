package app.stillbell.core

/** One bell at one point of the timeline. */
data class Strike(val atMs: Long, val moment: Moment, val bell: Bell)

/** A stretch of the audio stream: either silence or a bell ringing. */
sealed interface Segment {
    val durationMs: Long

    data class Silence(override val durationMs: Long) : Segment
    data class Ring(val bell: Bell) : Segment {
        override val durationMs get() = bell.durationMs
    }
}

/**
 * A whole sit laid out on one timeline, in milliseconds from the moment playback starts:
 *
 * lead-in, warm-up, start bell, sitting (with interval bells), end bell, ring-out.
 *
 * The app plays this as a single continuous audio stream, silence included. The audio clock then does the
 * timing, so a bell cannot be late because the phone dozed off, and the headphone amplifier never
 * switches on or off around a bell, which on many headphones is audible as a click or a rise in hiss.
 */
data class SessionPlan(
    val sitMs: Long,
    val warmUpMs: Long = 0,
    val intervalMs: Long = 0,
    val startBell: Bell? = null,
    val intervalBell: Bell? = null,
    val endBell: Bell? = null,
) {
    init {
        require(sitMs > 0) { "A sit needs a length" }
        require(warmUpMs >= 0 && intervalMs >= 0)
    }

    /** Bluetooth headphones swallow the first moments of a stream while they wake up. */
    val sitStartMs: Long get() = LEAD_IN_MS + warmUpMs
    val sitEndMs: Long get() = sitStartMs + sitMs
    val totalMs: Long get() = segments.sumOf { it.durationMs }

    val strikes: List<Strike> = buildList {
        startBell?.let { add(Strike(sitStartMs, Moment.Start, it)) }
        if (intervalBell != null && intervalMs > 0) {
            // An interval that lands on the end belongs to the end bell.
            for (at in intervalMs until sitMs step intervalMs) {
                add(Strike(sitStartMs + at, Moment.Interval, intervalBell))
            }
        }
        endBell?.let { add(Strike(sitEndMs, Moment.End, it)) }
    }

    val segments: List<Segment> = buildList {
        var cursor = 0L
        for (strike in strikes) {
            check(strike.atMs >= cursor) { "Bells overlap" }
            if (strike.atMs > cursor) add(Segment.Silence(strike.atMs - cursor))
            add(Segment.Ring(strike.bell))
            cursor = strike.atMs + strike.bell.durationMs
        }
        // Without an end bell the stream still has to last until the end of the sit.
        if (cursor < sitEndMs) add(Segment.Silence(sitEndMs - cursor))
    }

    /** The lead-in is not counted: ten seconds to settle in should start at ten. */
    fun warmUpLeftMs(positionMs: Long): Long = (sitStartMs - positionMs).coerceIn(0, warmUpMs)
    fun satMs(positionMs: Long): Long = (positionMs - sitStartMs).coerceIn(0, sitMs)
    fun leftMs(positionMs: Long): Long = sitMs - satMs(positionMs)
    fun progress(positionMs: Long): Float = satMs(positionMs).toFloat() / sitMs

    /** The bell that is ringing at [positionMs], if any. */
    fun ringing(positionMs: Long): Strike? =
        strikes.lastOrNull { it.atMs <= positionMs }?.takeIf { positionMs < it.atMs + it.bell.durationMs }

    /**
     * Where playback should jump to when the audio has fallen behind [clockMs], the position it would have
     * reached by the system clock. Null if it is on time or a bell is ringing. Never jumps over a bell.
     */
    fun catchUp(positionMs: Long, clockMs: Long): Long? {
        if (clockMs - positionMs < TOLERATED_LAG_MS || ringing(positionMs) != null) return null
        val nextBell = strikes.firstOrNull { it.atMs > positionMs }?.atMs ?: totalMs
        return minOf(clockMs, nextBell)
    }

    /** Compact text form, used to hand the plan to the playback service. */
    fun encode(): String = listOf(
        VERSION, sitMs, warmUpMs, intervalMs,
        startBell?.id.orEmpty(), intervalBell?.id.orEmpty(), endBell?.id.orEmpty(),
    ).joinToString("|")

    companion object {
        const val LEAD_IN_MS = 1000L

        /** More than the start-up delay of Bluetooth headphones, less than anyone would notice in a sit. */
        const val TOLERATED_LAG_MS = 1000L
        private const val VERSION = "1"

        fun of(settings: TimerSettings) = SessionPlan(
            sitMs = settings.minutes * 60_000L,
            warmUpMs = settings.warmUpSeconds * 1000L,
            intervalMs = settings.intervalMinutes * 60_000L,
            startBell = settings.startBell,
            intervalBell = settings.intervalBell,
            endBell = settings.endBell,
        )

        fun decode(text: String): SessionPlan? {
            val parts = text.split("|")
            if (parts.size != 7 || parts[0] != VERSION) return null
            return runCatching {
                SessionPlan(
                    sitMs = parts[1].toLong(),
                    warmUpMs = parts[2].toLong(),
                    intervalMs = parts[3].toLong(),
                    startBell = Bell.of(parts[4]),
                    intervalBell = Bell.of(parts[5]),
                    endBell = Bell.of(parts[6]),
                )
            }.getOrNull()
        }
    }
}
