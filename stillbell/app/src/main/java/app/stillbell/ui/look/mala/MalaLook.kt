package app.stillbell.ui.look.mala

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.stillbell.R
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.data.Sit
import app.stillbell.playback.RunningSit
import app.stillbell.ui.TimerRows
import app.stillbell.ui.look.HomeActions
import app.stillbell.ui.look.Look
import app.stillbell.ui.look.Numeral
import app.stillbell.ui.look.SittingActions
import app.stillbell.ui.look.SittingControls
import app.stillbell.ui.look.SystemBarIcons
import app.stillbell.ui.look.TopRow
import app.stillbell.ui.look.rememberStrikePulse
import app.stillbell.ui.look.sittingCaption
import app.stillbell.ui.look.sittingClock
import app.stillbell.ui.look.typography
import app.stillbell.ui.minutesText
import app.stillbell.ui.streakText

private val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

private val Robe = darkColorScheme(
    primary = Color(0xFFF2AC48),
    onPrimary = Color(0xFF2C0F12),
    primaryContainer = Color(0xFF5C2A20),
    onPrimaryContainer = Color(0xFFFBDDB0),
    secondaryContainer = Color(0xFF5C2A20),
    onSecondaryContainer = Color(0xFFFBDDB0),
    background = Color(0xFF260C11),
    onBackground = Color(0xFFF6E8DC),
    surface = Color(0xFF260C11),
    onSurface = Color(0xFFF6E8DC),
    surfaceContainer = Color(0xFF34141A),
    surfaceContainerHigh = Color(0xFF3F1A20),
    surfaceContainerHighest = Color(0xFF52262B),
    onSurfaceVariant = Color(0xFFD0AFA5),
    outline = Color(0xFF9C7168),
    outlineVariant = Color(0xFF52262B),
    inverseSurface = Color(0xFFF6E8DC),
    inverseOnSurface = Color(0xFF260C11),
)

/** A string of prayer beads, one per minute. Everything about the sit is visible at once. */
object MalaLook : Look {

    @Composable
    override fun Theme(content: @Composable () -> Unit) {
        SystemBarIcons(dark = false)
        MaterialTheme(colorScheme = Robe, typography = typography(Barlow, Barlow), content = content)
    }

    @Composable
    override fun Home(timer: TimerSettings, streak: Streak, actions: HomeActions) {
        Halves(
            top = { TopRow(streak, actions) },
            ring = { size ->
                BeadDial(timer, actions.setMinutes, Modifier.size(size))
                Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Numeral(timer.minutes.toString(), size * 0.27f, FontWeight.Light)
                    Numeral(
                        pluralStringResource(R.plurals.minutes_unit, timer.minutes),
                        (size * 0.06f).coerceAtLeast(14.dp), FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            below = {
                TimerRows(timer, actions.open, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
                WideButton(stringResource(R.string.begin), actions.begin)
            },
        )
    }

    @Composable
    override fun Sitting(sit: RunningSit, actions: SittingActions) {
        val pulse = rememberStrikePulse(sit)
        Halves(
            top = null,
            ring = { size ->
                BeadProgress(sit.plan, sit.positionMs, pulse, Modifier.size(size))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Numeral(sittingClock(sit), size * 0.18f, FontWeight.Light)
                    val caption = sittingCaption(sit)
                    if (caption.isNotEmpty()) {
                        Text(
                            caption,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            below = {
                SittingControls(sit, actions, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 32.dp))
            },
        )
    }

    @Composable
    override fun Finished(sit: Sit, streak: Streak, onDone: () -> Unit) {
        Halves(
            top = null,
            ring = { size ->
                Beads(count = 27, lit = { 1f }, modifier = Modifier.size(size))
                Column(Modifier.widthIn(max = size * 0.62f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.finished, minutesText((sit.satMs / 60_000).toInt())),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        streakText(streak.current),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            below = { WideButton(stringResource(R.string.done), onDone) },
        )
    }

    /** The ring above the rest, or beside it when the window is wide. */
    @Composable
    private fun Halves(
        top: (@Composable () -> Unit)?,
        ring: @Composable (Dp) -> Unit,
        below: @Composable ColumnScope.() -> Unit,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Ring(Modifier.weight(1f).fillMaxHeight(), ring)
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center) {
                        top?.invoke()
                        below()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    top?.invoke()
                    Ring(Modifier.weight(1f).fillMaxWidth().heightIn(min = 180.dp), ring)
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) { below() }
                }
            }
        }
    }

    @Composable
    private fun Ring(modifier: Modifier, ring: @Composable (Dp) -> Unit) {
        BoxWithConstraints(modifier.padding(16.dp), Alignment.Center) {
            val size = min(min(maxWidth, maxHeight), 460.dp)
            Box(contentAlignment = Alignment.Center) { ring(size) }
        }
    }
}

@Composable
private fun WideButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .heightIn(min = 60.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium))
    }
}
