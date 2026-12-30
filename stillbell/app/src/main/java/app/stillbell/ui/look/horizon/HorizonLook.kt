package app.stillbell.ui.look.horizon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.stillbell.R
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.data.Sit
import app.stillbell.playback.RunningSit
import app.stillbell.ui.bellText
import app.stillbell.ui.everyMinutesText
import app.stillbell.ui.look.HomeActions
import app.stillbell.ui.look.Look
import app.stillbell.ui.look.Numeral
import app.stillbell.ui.look.Page
import app.stillbell.ui.look.SittingActions
import app.stillbell.ui.look.SittingControls
import app.stillbell.ui.look.SystemBarIcons
import app.stillbell.ui.look.TopRow
import app.stillbell.ui.look.minutesSlider
import app.stillbell.ui.look.rememberStrikePulse
import app.stillbell.ui.look.sittingCaption
import app.stillbell.ui.look.sittingClock
import app.stillbell.ui.look.typography
import app.stillbell.ui.minutesText
import app.stillbell.ui.streakText
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val Jost = FontFamily(
    Font(R.font.jost_extralight, FontWeight.ExtraLight),
    Font(R.font.jost_regular, FontWeight.Normal),
    Font(R.font.jost_medium, FontWeight.Medium),
)

private val Dusk = darkColorScheme(
    primary = Color(0xFFF7BE84),
    onPrimary = Color(0xFF2A1A2E),
    primaryContainer = Color(0xFF4A3558),
    onPrimaryContainer = Color(0xFFFBE3CB),
    secondaryContainer = Color(0xFF4A3558),
    onSecondaryContainer = Color(0xFFFBE3CB),
    background = Color(0xFF14183A),
    onBackground = Color(0xFFF2EFF4),
    surface = Color(0xFF14183A),
    onSurface = Color(0xFFF2EFF4),
    surfaceContainer = Color(0xFF1E2249),
    surfaceContainerHigh = Color(0xFF252A55),
    surfaceContainerHighest = Color(0xFF313665),
    onSurfaceVariant = Color(0xFFB9B9D2),
    outline = Color(0xFF8385A8),
    outlineVariant = Color(0xFF353A66),
    inverseSurface = Color(0xFFF2EFF4),
    inverseOnSurface = Color(0xFF14183A),
)

/** How high the sun stands for a given time. The square root leaves short sits enough room to be precise. */
internal fun altitude(minutes: Float): Float = sqrt(minutes.coerceAtLeast(0f) / TimerSettings.MAX_MINUTES)

internal fun minutesAt(altitude: Float): Int {
    val minutes = altitude.coerceIn(0f, 1f).let { it * it } * TimerSettings.MAX_MINUTES
    val rounded = if (minutes > 60) (minutes / 5).roundToInt() * 5 else minutes.roundToInt()
    return rounded.coerceIn(TimerSettings.MIN_MINUTES, TimerSettings.MAX_MINUTES)
}

/** The height of the sun is the time left. Drag it up to sit longer, then watch it set. */
object HorizonLook : Look {

    @Composable
    override fun Theme(content: @Composable () -> Unit) {
        SystemBarIcons(dark = false)
        MaterialTheme(colorScheme = Dusk, typography = typography(Jost, Jost), content = content)
    }

    @Composable
    override fun Home(timer: TimerSettings, streak: Streak, actions: HomeActions) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The land has to carry the buttons, however tall large text makes them.
            var landHeight by remember { mutableIntStateOf(0) }
            val scene = Scene(maxWidth, maxHeight, land = with(LocalDensity.current) { landHeight.toDp() })
            val minutes by rememberUpdatedState(timer.minutes)
            val setMinutes by rememberUpdatedState(actions.setMinutes)
            var dragged by remember { mutableStateOf<Float?>(null) }
            var last by remember { mutableFloatStateOf(0f) }
            val haptics = LocalHapticFeedback.current
            val height = dragged ?: altitude(timer.minutes.toFloat())

            OnSky {
                Sky(height, scene, handle = true)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(scene.horizon)
                        .minutesSlider(timer.minutes, actions.setMinutes)
                        .pointerInput(scene) {
                            val range = scene.sunRange.toPx()
                            detectVerticalDragGestures(
                                onDragStart = {
                                    last = altitude(minutes.toFloat())
                                    dragged = last
                                },
                                onDragEnd = { dragged = null },
                                onDragCancel = { dragged = null },
                            ) { change, amount ->
                                change.consume()
                                last = (last - amount / range).coerceIn(altitude(1f), 1f)
                                dragged = last
                                val next = minutesAt(last)
                                if (next != minutes) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    setMinutes(next)
                                }
                            }
                        },
                )
                val shown = dragged?.let(::minutesAt) ?: timer.minutes
                Column(
                    Modifier
                        .padding(start = scene.margin)
                        // The number travels with the sun, but stays clear of the row at the top.
                        .offset(y = scene.numberTop(height))
                        .clearAndSetSemantics { },
                ) {
                    Numeral(shown.toString(), Scene.NUMBER, FontWeight.ExtraLight)
                    Numeral(
                        pluralStringResource(R.plurals.minutes_unit, shown), Scene.UNIT, FontWeight.Medium,
                        Modifier.padding(start = 6.dp),
                    )
                }
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    TopRow(streak, actions, color = Color.White)
                    Spacer(Modifier.weight(1f))
                    Column(
                        Modifier.fillMaxWidth().onSizeChanged { landHeight = it.height }
                            .padding(horizontal = 24.dp).padding(bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { actions.open(Page.Overview) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Text(summary(timer), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                        WhiteButton(stringResource(R.string.begin), actions.begin)
                    }
                }
            }
        }
    }

    @Composable
    override fun Sitting(sit: RunningSit, actions: SittingActions) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scene = Scene(maxWidth, maxHeight)
            val left = sit.plan.leftMs(sit.positionMs) / 60_000f
            val set = sit.plan.progress(sit.positionMs)
            OnSky {
                // Drops just below the horizon by the time the closing bell rings.
                Sky(altitude(left) - SUNSET * set, scene, pulse = rememberStrikePulse(sit))
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Numeral(
                        sittingClock(sit), 68.dp, FontWeight.ExtraLight,
                        Modifier.padding(start = scene.margin, top = 32.dp, bottom = 8.dp),
                    )
                    Text(
                        sittingCaption(sit),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = scene.margin + 4.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    SittingControls(
                        sit, actions, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 32.dp), Color.White,
                    )
                }
            }
        }
    }

    @Composable
    override fun Finished(sit: Sit, streak: Streak, onDone: () -> Unit) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scene = Scene(maxWidth, maxHeight)
            OnSky {
                Sky(-SUNSET, scene)
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 24.dp)) {
                    Text(
                        stringResource(R.string.finished, minutesText((sit.satMs / 60_000).toInt())),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Normal),
                        modifier = Modifier.padding(start = scene.margin, end = 24.dp, top = 48.dp),
                    )
                    Text(
                        streakText(streak.current),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = scene.margin, top = 8.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    WhiteButton(
                        stringResource(R.string.done), onDone,
                        Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun OnSky(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
}

private const val SUNSET = 0.13f

@Composable
private fun WhiteButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.widthIn(max = 400.dp).fillMaxWidth().heightIn(min = 60.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFDF6EE), contentColor = Color(0xFF232450)),
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun summary(timer: TimerSettings): String {
    val interval = timer.intervalBell?.takeIf { timer.activeInterval > 0 }?.let {
        stringResource(R.string.summary_interval, bellText(it), everyMinutesText(timer.activeInterval))
    }
    val bells = listOfNotNull(timer.startBell?.let { bellText(it) }, interval, timer.endBell?.let { bellText(it) })
    return if (bells.isEmpty()) stringResource(R.string.summary_silent) else bells.joinToString(" · ")
}
