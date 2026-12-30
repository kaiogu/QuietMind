package app.stillbell.ui.look.horizon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

/** Where things are, for a window of a given size. */
internal data class Scene(val width: Dp, val height: Dp, val land: Dp = 0.dp) {
    private val short = height < 480.dp
    val horizon = minOf(height * if (short) 0.62f else 0.7f, height - land - height * 0.075f)
    val top = if (short) 20.dp else 90.dp
    val sunRange = horizon - top - 40.dp
    val sunX = width * if (width > height) 0.6f else 0.74f
    val margin = if (width > height) 72.dp else 30.dp
    fun sunY(altitude: Float): Dp = horizon - sunRange * altitude

    /** The number travels with the sun, but stays clear of the row at the top and of the land. */
    fun numberTop(altitude: Float): Dp {
        val block = NUMBER + UNIT
        val lowest = horizon - block - 20.dp
        return (sunY(altitude) - block / 2).coerceIn(minOf(if (short) 48.dp else 104.dp, lowest), lowest)
    }

    companion object {
        val NUMBER = 104.dp
        val UNIT = 24.dp
    }
}

/** Sky colours from zenith to horizon, and the land, for one height of the sun. */
private class Light(val at: Float, val high: Color, val middle: Color, val low: Color, val far: Color, val near: Color)

private val DAY = listOf(
    Light(-0.13f, Color(0xFF070B1F), Color(0xFF10163A), Color(0xFF2B2A5C), Color(0xFF12163A), Color(0xFF0A0D24)),
    Light(-0.02f, Color(0xFF1B2150), Color(0xFF53396F), Color(0xFFC0605F), Color(0xFF2A2250), Color(0xFF171638)),
    Light(0.12f, Color(0xFF2B3A78), Color(0xFF8A5C86), Color(0xFFF0915C), Color(0xFF4A3264), Color(0xFF241F4B)),
    Light(0.33f, Color(0xFF2F5594), Color(0xFF7C82AE), Color(0xFFF4BC8A), Color(0xFF55517F), Color(0xFF2A3160)),
    Light(0.62f, Color(0xFF2B68A8), Color(0xFF6796C2), Color(0xFFDCD8C8), Color(0xFF4C6B93), Color(0xFF27436F)),
    Light(1.00f, Color(0xFF1F66AE), Color(0xFF4C93CB), Color(0xFFB5D5E2), Color(0xFF417199), Color(0xFF214B73)),
)

private fun lightAt(altitude: Float): Light {
    val above = DAY.firstOrNull { it.at >= altitude } ?: return DAY.last()
    val below = DAY.lastOrNull { it.at < altitude } ?: return DAY.first()
    val t = (altitude - below.at) / (above.at - below.at)
    return Light(
        altitude, lerp(below.high, above.high, t), lerp(below.middle, above.middle, t), lerp(below.low, above.low, t),
        lerp(below.far, above.far, t), lerp(below.near, above.near, t),
    )
}

private class Star(val x: Float, val y: Float, val size: Float, val shine: Float)

@Composable
internal fun Sky(altitude: Float, scene: Scene, handle: Boolean = false, pulse: () -> Float = { 1f }) {
    val stars = remember {
        val random = Random(5)
        List(90) {
            Star(random.nextFloat(), random.nextFloat(), 0.6f + random.nextFloat() * 1.1f, 0.35f + random.nextFloat() * 0.65f)
        }
    }
    val light = lightAt(altitude)
    Canvas(Modifier.fillMaxSize()) {
        val horizon = scene.horizon.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to light.high, 0.55f to light.middle, 1f to light.low,
                startY = 0f, endY = horizon,
            ),
        )
        // Away from the sun the sky is darker, which also keeps the white text readable in the glow.
        drawRect(Brush.horizontalGradient(0f to SHADE, 1f to SHADE.copy(alpha = 0f), endX = scene.sunX.toPx() * 0.95f))
        val night = ((0.02f - altitude) / 0.15f).coerceIn(0f, 1f)
        if (night > 0f) {
            stars.forEach { star ->
                val at = Offset(star.x * size.width, star.y * horizon * 0.94f)
                drawCircle(Color.White.copy(alpha = star.shine * night), star.size.dp.toPx(), at)
            }
        }
        val sun = Offset(scene.sunX.toPx(), scene.sunY(altitude).toPx())
        sun(sun, altitude, pulse())
        if (handle) arrows(sun)
        // Land: a far ridge, then the near one that carries the buttons.
        ridge(horizon, 0.030f, 1.7f, 0.6f, light.far)
        ridge(horizon + size.height * 0.045f, 0.022f, 1.1f, 2.4f, light.near)
    }
}

private fun DrawScope.sun(at: Offset, altitude: Float, pulse: Float) {
    val radius = 34.dp.toPx()
    val warmth = (1f - altitude / 0.6f).coerceIn(0f, 1f)
    val disc = lerp(Color(0xFFFFF8E7), Color(0xFFFFC98A), warmth)
    val dim = ((altitude + 0.13f) / 0.13f).coerceIn(0f, 1f)
    val glow = radius * 5.5f
    drawCircle(
        Brush.radialGradient(
            0f to disc.copy(alpha = 0.55f * dim), 0.3f to disc.copy(alpha = 0.2f * dim), 1f to disc.copy(alpha = 0f),
            center = at, radius = glow,
        ),
        glow, at,
    )
    if (pulse < 1f) {
        repeat(3) { ring ->
            val spread = (pulse * 1.3f - ring * 0.14f).coerceIn(0f, 1f)
            drawCircle(disc.copy(alpha = 0.35f * (1 - spread)), radius * (1f + 7f * spread), at, style = Stroke(1.5f.dp.toPx()))
        }
    }
    drawCircle(disc, radius, at)
}

/** Small arrows above and below the sun, to show that it can be dragged. */
private fun DrawScope.arrows(at: Offset) {
    val wing = 7.dp.toPx()
    for (up in listOf(-1f, 1f)) {
        val tip = Offset(at.x, at.y + up * 56.dp.toPx())
        for (side in listOf(-1f, 1f)) {
            drawLine(
                Color.White.copy(alpha = 0.85f), tip, Offset(tip.x + side * wing, tip.y - up * wing * 0.8f),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
}

private val SHADE = Color(0x8C1C1A48)

private fun DrawScope.ridge(base: Float, height: Float, waves: Float, phase: Float, color: Color) {
    val path = Path()
    val steps = 60
    path.moveTo(0f, size.height)
    for (i in 0..steps) {
        val x = i / steps.toFloat()
        val rise = sin(x * waves * 6.28f + phase) + 0.45f * sin(x * waves * 14.6f + phase * 2.3f)
        path.lineTo(x * size.width, base - rise * height * size.height * 0.6f)
    }
    path.lineTo(size.width, size.height)
    path.close()
    drawPath(path, color)
}
