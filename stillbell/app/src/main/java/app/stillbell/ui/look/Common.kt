package app.stillbell.ui.look

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.stillbell.R
import app.stillbell.core.Streak
import app.stillbell.core.TimerSettings
import app.stillbell.playback.RunningSit
import app.stillbell.ui.clockText
import app.stillbell.ui.minutesText
import app.stillbell.ui.streakText
import kotlin.math.roundToInt

/** Streak on the left (it opens the journal), settings on the right. */
@Composable
fun TopRow(
    streak: Streak,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = actions.openJournal, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
            Icon(painterResource(R.drawable.ic_journal), contentDescription = null, tint = LocalContentColor.current)
            Text(
                streakText(streak.current),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = actions.openSettings) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), tint = color)
        }
    }
}

/** Pause and end. Words rather than bare icons: nobody should have to guess with their eyes half closed. */
@Composable
fun SittingControls(
    sit: RunningSit,
    actions: SittingActions,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Row(modifier, Arrangement.spacedBy(20.dp)) {
        if (sit.paused) {
            Control(R.drawable.ic_play, stringResource(R.string.resume), color, actions.resume)
        } else {
            Control(R.drawable.ic_pause, stringResource(R.string.pause), color, actions.pause)
        }
        Control(R.drawable.ic_stop, stringResource(R.string.end), color, actions.end)
    }
}

@Composable
private fun Control(icon: Int, label: String, color: Color, onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Icon(painterResource(icon), contentDescription = null, tint = LocalContentColor.current)
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
    }
}

/** What the big number should read: the warm-up counting down, then the sit counting down. */
@Composable
fun sittingClock(sit: RunningSit): String {
    val settling = sit.plan.warmUpLeftMs(sit.positionMs)
    val shown = if (settling > 0) settling else sit.plan.leftMs(sit.positionMs)
    return clockText(shown, LocalLocale.current.platformLocale)
}

@Composable
fun sittingCaption(sit: RunningSit): String = when {
    sit.paused -> stringResource(R.string.paused)
    sit.plan.warmUpLeftMs(sit.positionMs) > 0 -> stringResource(R.string.settling)
    else -> ""
}

/** Runs from 0 to 1 while a bell opens up. Stays at 1 when animations are switched off in the system. */
@Composable
fun rememberStrikePulse(sit: RunningSit): () -> Float {
    val strike = sit.plan.ringing(sit.positionMs)
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(strike?.atMs) {
        if (strike != null && sit.positionMs - strike.atMs < 1_500) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(durationMillis = 7_000, easing = LinearOutSlowInEasing))
        }
    }
    return { pulse.value }
}

/** Makes a custom drag control behave like a slider for TalkBack, Switch Access and keyboards. */
@Composable
fun Modifier.minutesSlider(minutes: Int, setMinutes: (Int) -> Unit): Modifier {
    val label = stringResource(R.string.duration)
    val value = minutesText(minutes)
    return semantics {
        contentDescription = label
        stateDescription = value
        progressBarRangeInfo = ProgressBarRangeInfo(
            current = minutes.toFloat(),
            range = TimerSettings.MIN_MINUTES.toFloat()..TimerSettings.MAX_MINUTES.toFloat(),
        )
        setProgress { target ->
            setMinutes(target.roundToInt())
            true
        }
    }
}

/** Status and navigation bar icons follow the look, not the system's dark mode. */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

/** The Material type scale in a look's own fonts. */
fun typography(display: FontFamily, text: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.on(family: FontFamily) = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.on(display),
        displayMedium = base.displayMedium.on(display),
        displaySmall = base.displaySmall.on(display),
        headlineLarge = base.headlineLarge.on(display),
        headlineMedium = base.headlineMedium.on(display),
        headlineSmall = base.headlineSmall.on(display),
        titleLarge = base.titleLarge.on(display),
        titleMedium = base.titleMedium.on(text),
        titleSmall = base.titleSmall.on(text),
        bodyLarge = base.bodyLarge.on(text),
        bodyMedium = base.bodyMedium.on(text),
        bodySmall = base.bodySmall.on(text),
        labelLarge = base.labelLarge.on(text),
        labelMedium = base.labelMedium.on(text),
        labelSmall = base.labelSmall.on(text),
    )
}

/** Tabular figures, so that a running clock does not wobble. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum, lnum")

/**
 * A number [height] tall, taking up exactly that much room whatever space the font adds above and below.
 * It is sized in dp, because it is several times larger than any text setting asks for and has to fit the
 * drawing around it.
 */
@Composable
fun Numeral(text: String, height: Dp, weight: FontWeight, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val size = with(LocalDensity.current) { height.toSp() }
    Text(
        text,
        modifier.height(height).wrapContentHeight(unbounded = true),
        color = color,
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.displayLarge.tabular
            .copy(fontSize = size, lineHeight = TextUnit.Unspecified, fontWeight = weight),
    )
}
