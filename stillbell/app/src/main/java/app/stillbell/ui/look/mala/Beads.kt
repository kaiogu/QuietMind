package app.stillbell.ui.look.mala

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.stillbell.core.SessionPlan
import app.stillbell.core.TimerSettings
import app.stillbell.ui.look.minutesSlider
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Cord = Color(0xFF6B3A2C)
private val Wood = Color(0xFF55261F)
private val Saffron = Color(0xFFF2AC48)
private val Coral = Color(0xFFE8663F)
private val Turquoise = Color(0xFF55B5A6)

/** Colour of the first, second and third hour. */
private val HOURS = listOf(Saffron, Coral, Turquoise)
private const val ROUND = 60

/** The guru bead takes up two places at the top, so the others start one and a half places from its middle. */
private const val GURU_SLOTS = 2
private const val FIRST_BEAD = 1.5f

/** How large the ring of beads is within its square. */
private const val RING = 0.88f

/** Turn the string of beads to choose the minutes: once around is an hour. Or tap the bead for a minute. */
@Composable
internal fun BeadDial(timer: TimerSettings, setMinutes: (Int) -> Unit, modifier: Modifier = Modifier) {
    val minutes by rememberUpdatedState(timer.minutes)
    val set by rememberUpdatedState(setMinutes)
    val haptics = LocalHapticFeedback.current
    var turned by remember { mutableFloatStateOf(0f) }
    val hour = (timer.minutes - 1) / ROUND
    val inHour = timer.minutes - hour * ROUND
    val interval = timer.activeInterval
    Beads(
        count = ROUND,
        lit = { if (it < inHour) 1f else 0f },
        color = HOURS[hour],
        unlit = if (hour == 0) Wood else lerp(HOURS[hour - 1], Wood, 0.45f),
        marked = { interval > 0 && (it + 1 + hour * ROUND) % interval == 0 && it + 1 < inHour },
        modifier = modifier
            .minutesSlider(timer.minutes, setMinutes)
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val ring = min(size.width, size.height) / 2f * RING
                    val bead = beadAt(tap - Offset(size.width / 2f, size.height / 2f), ring)
                    if (bead != null) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        set(((minutes - 1) / ROUND * ROUND + bead + 1).coerceAtMost(TimerSettings.MAX_MINUTES))
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(onDragStart = { turned = minutes.toFloat() }) { change, _ ->
                    change.consume()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val from = change.previousPosition - center
                    val to = change.position - center
                    var angle = atan2(to.y, to.x) - atan2(from.y, from.x)
                    if (angle > PI) angle -= 2 * PI.toFloat()
                    if (angle < -PI) angle += 2 * PI.toFloat()
                    turned = (turned + angle / (2 * PI.toFloat()) * ROUND)
                        .coerceIn(TimerSettings.MIN_MINUTES.toFloat(), TimerSettings.MAX_MINUTES.toFloat())
                    val next = turned.roundToInt()
                    if (next != minutes) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        set(next)
                    }
                }
            },
    )
}

/** The bead near [tap], measured from the centre of a ring with radius [ring]. Null for the guru bead or a miss. */
internal fun beadAt(tap: Offset, ring: Float): Int? {
    if (tap.getDistance() !in ring * 0.75f..ring * 1.2f) return null
    val turn = (atan2(tap.y, tap.x) / (2 * PI.toFloat()) + 1.25f) % 1f
    return (turn * (ROUND + GURU_SLOTS) - FIRST_BEAD).roundToInt().takeIf { it in 0 until ROUND }
}

/** One bead lights up for every minute sat. Sits over an hour share out 60 beads. */
@Composable
internal fun BeadProgress(plan: SessionPlan, positionMs: Long, pulse: () -> Float, modifier: Modifier = Modifier) {
    val count = (plan.sitMs / 60_000).toInt().coerceIn(1, ROUND)
    val done = plan.progress(positionMs) * count
    val perBead = plan.sitMs / count
    Beads(
        count = count,
        lit = { (done - it).coerceIn(0f, 1f) },
        marked = { bead ->
            plan.intervalBell != null && plan.intervalMs >= perBead && bead + 1 < count &&
                (bead + 1) * perBead / plan.intervalMs > bead * perBead / plan.intervalMs
        },
        pulse = pulse,
        modifier = modifier,
    )
}

/**
 * Beads on a cord, clockwise from the top, where the larger guru bead hangs.
 * [marked] beads are spacers: they show where an interval bell rings.
 */
@Composable
internal fun Beads(
    count: Int,
    lit: (Int) -> Float,
    modifier: Modifier = Modifier,
    color: Color = Saffron,
    unlit: Color = Wood,
    marked: (Int) -> Boolean = { false },
    pulse: () -> Float = { 1f },
) {
    Canvas(modifier) {
        val ring = size.minDimension / 2 * RING
        val step = 2 * PI.toFloat() / (count + GURU_SLOTS)
        val bead = min(ring * step * 0.46f, 13.dp.toPx())
        val spread = pulse()
        if (spread < 1f) {
            repeat(3) { i ->
                val at = (spread * 1.25f - i * 0.12f).coerceIn(0f, 1f)
                drawCircle(color.copy(alpha = 0.28f * (1 - at)), ring * (0.9f - 0.5f * at), style = Stroke(1.5f.dp.toPx()))
            }
        }
        drawCircle(Cord, ring, style = Stroke(1.5f.dp.toPx()))
        fun place(slot: Float): Offset {
            val angle = slot * step - PI.toFloat() / 2
            return Offset(center.x + cos(angle) * ring, center.y + sin(angle) * ring)
        }
        for (i in 0 until count) {
            val glow = lit(i)
            val at = place(i + FIRST_BEAD)
            bead(at, if (marked(i)) bead * 1.35f else bead, lerp(unlit, color, glow))
        }
        bead(place(0f), min(ring * 0.075f, 15.dp.toPx()), color)
    }
}

private fun DrawScope.bead(at: Offset, radius: Float, color: Color) {
    drawCircle(
        Brush.radialGradient(
            0f to lerp(color, Color.White, 0.32f), 0.45f to color, 1f to lerp(color, Color.Black, 0.34f),
            center = at + Offset(-radius * 0.35f, -radius * 0.4f), radius = radius * 1.6f,
        ),
        radius, at,
    )
}
