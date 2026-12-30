package app.stillbell.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.stillbell.R
import app.stillbell.core.Bell
import app.stillbell.core.TimerSettings
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** "8:05" or "1:08:05". Rounded up, so a full 20 minutes reads 20:00 and zero means over. */
fun clockText(ms: Long, locale: Locale): String {
    val seconds = (ms + 999) / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
    return if (h > 0) String.format(locale, "%d:%02d:%02d", h, m, s) else String.format(locale, "%d:%02d", m, s)
}

@Composable
fun minutesText(minutes: Int): String = pluralStringResource(R.plurals.minutes, minutes, minutes)

@Composable
fun secondsText(seconds: Int): String =
    if (seconds >= 60 && seconds % 60 == 0) minutesText(seconds / 60)
    else pluralStringResource(R.plurals.seconds, seconds, seconds)

@Composable
fun bellText(bell: Bell?): String = stringResource(bell?.label ?: R.string.bell_none)

@Composable
fun warmUpText(seconds: Int): String =
    if (seconds == 0) stringResource(R.string.off) else secondsText(seconds)

/** "every minute" or "every 5 minutes", for use inside a sentence. */
@Composable
fun everyMinutesText(minutes: Int): String = pluralStringResource(R.plurals.every_minutes, minutes, minutes)

@Composable
fun intervalText(timer: TimerSettings): String =
    if (timer.activeInterval == 0) stringResource(R.string.off)
    else pluralStringResource(R.plurals.every_minutes_row, timer.activeInterval, timer.activeInterval)

@Composable
fun streakText(days: Int): String =
    if (days == 0) stringResource(R.string.streak_none) else pluralStringResource(R.plurals.streak_days, days, days)

/** The time the way the phone shows it, with 12 or 24 hours. */
@Composable
fun timeText(time: LocalTime): String {
    // Any day will do, as long as no clock change falls on it.
    val instant = LocalDate.of(2027, 1, 1).atTime(time).atZone(ZoneId.systemDefault()).toInstant()
    return DateFormat.getTimeFormat(LocalContext.current).format(Date.from(instant))
}
