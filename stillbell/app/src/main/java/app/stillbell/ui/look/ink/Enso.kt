package app.stillbell.ui.look.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** One hair of the brush: where it sits across the stroke, how much ink it holds, where it lifts off. */
private class Bristle(val across: Float, val ink: Float, val lift: Float, val land: Float, val wobble: Float)

/** A circle painted in one stroke. The ink runs out along the way, so the end is thin and streaky. */
@Composable
fun Enso(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    ghost: Boolean = false,
    ripple: () -> Float = { 1f },
) {
    val brush = remember {
        val random = Random(11)
        List(BRISTLES) { i ->
            val across = (i + 0.5f) / BRISTLES - 0.5f
            Bristle(
                across = across,
                ink = 0.55f + 0.45f * random.nextFloat(),
                // Hairs at the edge of the brush run dry first.
                lift = 1f - (random.nextFloat() * 0.34f) * (0.45f + 1.1f * kotlin.math.abs(across)),
                land = random.nextFloat() * 0.018f,
                wobble = random.nextFloat() * 6.28f,
            )
        }
    }
    Canvas(modifier) {
        val spread = ripple()
        if (spread < 1f) {
            repeat(3) { ring ->
                val at = (spread * 1.25f - ring * 0.12f).coerceIn(0f, 1f)
                drawCircle(
                    color.copy(alpha = 0.16f * (1 - at)),
                    radius = size.minDimension * (0.36f + 0.26f * at),
                    style = Stroke(1.5f * density),
                )
            }
        }
        if (ghost) stroke(brush, 1f, color.copy(alpha = 0.09f))
        if (progress > 0f) stroke(brush, progress, color)
    }
}

private fun DrawScope.stroke(brush: List<Bristle>, progress: Float, color: Color) {
    val outer = min(size.width, size.height) / 2
    val radius = outer * 0.84f
    val width = outer * 0.17f
    for (bristle in brush) {
        val path = Path()
        // Hairs do not all touch the paper at the same point, which leaves a frayed, wet edge.
        val fray = (bristle.ink - 0.775f) * 0.05f * (1f - progress)
        val last = min(progress + fray, bristle.lift)
        var t = bristle.land
        var first = true
        while (t < last) {
            val point = point(bristle, t, radius, width)
            if (first) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            first = false
            t += STEP
        }
        if (first) continue
        val end = point(bristle, last, radius, width)
        path.lineTo(end.x, end.y)
        drawPath(
            path,
            color.copy(alpha = color.alpha * bristle.ink),
            style = Stroke(width / BRISTLES * 1.5f, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.point(bristle: Bristle, t: Float, radius: Float, width: Float): Offset {
    // Pressing down, then slowly lifting.
    val pressure = (0.62f + 0.38f * min(1f, t / 0.06f)) * (1f - 0.62f * t.pow(1.6f))
    val drift = sin(t * 9f + bristle.wobble) * 0.012f
    val r = radius + width * pressure * (bristle.across + drift) - radius * 0.05f * t
    val angle = (-0.62f + t * SWEEP) * 2 * PI.toFloat()
    return Offset(center.x + cos(angle) * r, center.y + sin(angle) * r * 0.985f)
}

private const val BRISTLES = 30
private const val STEP = 0.008f
private const val SWEEP = 0.93f
