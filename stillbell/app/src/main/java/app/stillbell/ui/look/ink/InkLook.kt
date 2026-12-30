package app.stillbell.ui.look.ink

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.stillbell.R
import app.stillbell.core.Bell
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.data.Sit
import app.stillbell.playback.RunningSit
import app.stillbell.ui.everyMinutesText
import app.stillbell.ui.look.HomeActions
import app.stillbell.ui.look.Look
import app.stillbell.ui.look.Page
import app.stillbell.ui.look.SittingActions
import app.stillbell.ui.look.SittingControls
import app.stillbell.ui.look.SystemBarIcons
import app.stillbell.ui.look.TopRow
import app.stillbell.ui.look.rememberStrikePulse
import app.stillbell.ui.look.sittingCaption
import app.stillbell.ui.look.sittingClock
import app.stillbell.ui.look.tabular
import app.stillbell.ui.look.typography
import app.stillbell.ui.minutesText
import app.stillbell.ui.secondsText
import app.stillbell.ui.streakText

private val Mincho = FontFamily(
    Font(R.font.mincho_regular, FontWeight.Normal),
    Font(R.font.mincho_semibold, FontWeight.SemiBold),
)

private val Paper = lightColorScheme(
    primary = Color(0xFF26396B),
    onPrimary = Color(0xFFF3F6F8),
    primaryContainer = Color(0xFFD3DCEB),
    onPrimaryContainer = Color(0xFF1A2646),
    secondaryContainer = Color(0xFFD3DCEB),
    onSecondaryContainer = Color(0xFF1A2646),
    background = Color(0xFFEBEFF2),
    onBackground = Color(0xFF1C2744),
    surface = Color(0xFFEBEFF2),
    onSurface = Color(0xFF1C2744),
    surfaceContainer = Color(0xFFF4F7F9),
    surfaceContainerHigh = Color(0xFFF4F7F9),
    surfaceContainerHighest = Color(0xFFDCE3E9),
    onSurfaceVariant = Color(0xFF535F7C),
    outline = Color(0xFF7C88A3),
    outlineVariant = Color(0xFFCDD5DF),
    inverseSurface = Color(0xFF1C2744),
    inverseOnSurface = Color(0xFFEBEFF2),
)

private val Night = darkColorScheme(
    primary = Color(0xFFB4C6F0),
    onPrimary = Color(0xFF16203C),
    primaryContainer = Color(0xFF2B3A62),
    onPrimaryContainer = Color(0xFFDCE5F8),
    secondaryContainer = Color(0xFF2B3A62),
    onSecondaryContainer = Color(0xFFDCE5F8),
    background = Color(0xFF10172B),
    onBackground = Color(0xFFDDE4F0),
    surface = Color(0xFF10172B),
    onSurface = Color(0xFFDDE4F0),
    surfaceContainer = Color(0xFF18213A),
    surfaceContainerHigh = Color(0xFF1E2844),
    surfaceContainerHighest = Color(0xFF273252),
    onSurfaceVariant = Color(0xFF9FABC6),
    outline = Color(0xFF6F7C9B),
    outlineVariant = Color(0xFF2C3857),
    inverseSurface = Color(0xFFDDE4F0),
    inverseOnSurface = Color(0xFF10172B),
)

/** Indigo ink on cool paper. The timer is one sentence, and every part of it can be tapped. */
object InkLook : Look {

    @Composable
    override fun Theme(content: @Composable () -> Unit) {
        val night = isSystemInDarkTheme()
        SystemBarIcons(dark = !night)
        MaterialTheme(
            colorScheme = if (night) Night else Paper,
            typography = typography(display = Mincho, text = FontFamily.SansSerif),
            content = content,
        )
    }

    @Composable
    override fun Home(timer: TimerSettings, streak: Streak, actions: HomeActions) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth > maxHeight
            Column {
                TopRow(streak, actions)
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 40.dp), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) {
                        Sentence(timer, actions, Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        BeginButton(actions.begin)
                    }
                } else {
                    // With large text the sentence outgrows the screen, and then the whole page scrolls.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier)
                            Sentence(timer, actions, Modifier.padding(horizontal = 32.dp, vertical = 24.dp).widthIn(max = 560.dp))
                            BeginButton(actions.begin, Modifier.padding(bottom = 36.dp))
                        }
                    }
                }
            }
        }
    }

    @Composable
    override fun Sitting(sit: RunningSit, actions: SittingActions) {
        val pulse = rememberStrikePulse(sit)
        val ink = MaterialTheme.colorScheme.onBackground
        val progress = sit.plan.progress(sit.positionMs)
        AroundEnso(
            enso = { size ->
                Enso(progress, ink, Modifier.size(size), ghost = true, ripple = pulse)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sittingClock(sit), style = MaterialTheme.typography.displayMedium.tabular)
                    val caption = sittingCaption(sit)
                    if (caption.isNotEmpty()) Text(caption, style = MaterialTheme.typography.titleMedium)
                }
            },
            below = { SittingControls(sit, actions) },
        )
    }

    @Composable
    override fun Finished(sit: Sit, streak: Streak, onDone: () -> Unit) {
        AroundEnso(
            enso = { size ->
                Enso(1f, MaterialTheme.colorScheme.onBackground, Modifier.size(size))
                Column(Modifier.widthIn(max = size * 0.66f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.finished, minutesText((sit.satMs / 60_000).toInt())),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        streakText(streak.current),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            below = {
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.done), style = MaterialTheme.typography.titleLarge)
                }
            },
        )
    }

    @Composable
    private fun AroundEnso(
        enso: @Composable (size: Dp) -> Unit,
        below: @Composable () -> Unit,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth > maxHeight
            val size = min(min(maxWidth - 48.dp, maxHeight - if (wide) 32.dp else 160.dp), 420.dp)
            if (wide) {
                Row(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) { enso(size) }
                    below()
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f), Alignment.Center) { enso(size) }
                    Box(Modifier.heightIn(min = 112.dp).padding(bottom = 32.dp), Alignment.Center) { below() }
                }
            }
        }
    }
}

@Composable
private fun BeginButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, modifier = modifier, shape = CircleShape, color = Color.Transparent) {
        Box(Modifier.sizeIn(minWidth = 148.dp, minHeight = 148.dp), Alignment.Center) {
            Enso(1f, LocalContentColor.current, Modifier.size(148.dp))
            Text(stringResource(R.string.begin), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}

@Composable
private fun Sentence(timer: TimerSettings, actions: HomeActions, modifier: Modifier) {
    Text(
        text = sentence(timer, actions.open),
        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 29.sp, lineHeight = 46.sp),
        modifier = modifier,
    )
}

/** Fills the translated template, turning each placeholder into a link to its page of the timer sheet. */
@Composable
private fun sentence(timer: TimerSettings, open: (Page) -> Unit): AnnotatedString {
    val interval = timer.intervalBell.takeIf { timer.activeInterval > 0 }
    val parts = listOf(
        Page.Minutes to minutesText(timer.minutes),
        Page.WarmUp to if (timer.warmUpSeconds == 0) {
            stringResource(R.string.sentence_now)
        } else {
            stringResource(R.string.sentence_after, secondsText(timer.warmUpSeconds))
        },
        Page.StartBell to bellInSentence(timer.startBell),
        Page.Interval to if (interval == null) {
            stringResource(R.string.sentence_no_interval)
        } else {
            stringResource(R.string.sentence_interval, bellName(interval), everyMinutesText(timer.activeInterval))
        },
        Page.EndBell to bellInSentence(timer.endBell),
    )
    // Formatting with markers first keeps the word order in the translator's hands.
    val template = stringResource(R.string.sentence, MARK + "0", MARK + "1", MARK + "2", MARK + "3", MARK + "4")
    val style = TextLinkStyles(
        SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            textDecoration = TextDecoration.Underline,
        ),
    )
    return buildAnnotatedString {
        var rest = template
        while (true) {
            val at = rest.indexOf(MARK)
            if (at < 0) break
            append(rest.take(at))
            val (page, text) = parts[rest[at + 1].digitToInt()]
            withLink(LinkAnnotation.Clickable(page.name, style) { open(page) }) { append(text) }
            rest = rest.drop(at + 2)
        }
        append(rest)
    }
}

private const val MARK = "\u0001"

@Composable
private fun bellName(bell: Bell): String = stringResource(bell.label).replaceFirstChar { it.lowercase() }

@Composable
private fun bellInSentence(bell: Bell?): String =
    if (bell == null) stringResource(R.string.sentence_silence)
    else stringResource(R.string.sentence_bell, bellName(bell))
