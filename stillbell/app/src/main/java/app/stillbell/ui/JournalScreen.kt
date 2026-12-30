package app.stillbell.ui

import android.icu.text.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stillbell.R
import app.stillbell.data.Sit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun JournalRoute(onBack: () -> Unit, model: JournalViewModel = viewModel(factory = JournalViewModel.Factory)) {
    val state by model.state.collectAsStateWithLifecycle()
    JournalScreen(state ?: return, onBack, model::delete, model::restore)
}

@Composable
fun JournalScreen(state: JournalState, onBack: () -> Unit, onDelete: (Sit) -> Unit, onRestore: (Sit) -> Unit) {
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deleted = stringResource(R.string.journal_deleted)
    val undo = stringResource(R.string.undo)
    SecondaryPage(stringResource(R.string.journal), onBack, snackbars) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 24.dp, end = 24.dp,
                top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item { Totals(state) }
            item { Calendar(state, Modifier.padding(top = 28.dp)) }
            if (state.sits.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.journal_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                    )
                }
            } else {
                item {
                    Text(
                        stringResource(R.string.journal_sits),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 28.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
            }
            items(state.sits, key = { it.id }) { sit ->
                SitRow(
                    sit,
                    Modifier.animateItem(),
                    onDelete = {
                        onDelete(sit)
                        scope.launch {
                            snackbars.currentSnackbarData?.dismiss()
                            if (snackbars.showSnackbar(deleted, undo) == SnackbarResult.ActionPerformed) onRestore(sit)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Totals(state: JournalState) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        Total(streakNumber(state.streak.current), pluralStringResource(R.plurals.streak_current, state.streak.current), Modifier.weight(1f))
        Total(streakNumber(state.streak.best), stringResource(R.string.streak_best), Modifier.weight(1f))
        val minutes = state.totalMinutes.toInt()
        val hours = minutes >= 120
        Total(
            streakNumber(if (hours) minutes / 60 else minutes),
            if (hours) stringResource(R.string.total_hours) else pluralStringResource(R.plurals.total_minutes, minutes),
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun streakNumber(value: Int): String = String.format(LocalLocale.current.platformLocale, "%d", value)

@Composable
private fun Total(value: String, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text(value, style = MaterialTheme.typography.displaySmall)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Calendar(state: JournalState, modifier: Modifier) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(state.today).minusMonths(back.toLong())
    val earliest = state.sits.lastOrNull()?.day?.let(YearMonth::from) ?: month
    val locale = LocalLocale.current.platformLocale
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                monthTitle(month, locale),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = { back++ }, enabled = month > earliest) {
                Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.month_previous))
            }
            IconButton(onClick = { back-- }, enabled = back > 0) {
                Icon(painterResource(R.drawable.ic_next), stringResource(R.string.month_next))
            }
        }
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        val week = List(7) { firstDay.plus(it.toLong()) }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            week.forEach { day ->
                Text(
                    day.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        monthGrid(month, firstDay).forEach { days ->
            Row(Modifier.fillMaxWidth()) {
                days.forEach { day -> Day(day, state, Modifier.weight(1f)) }
            }
        }
    }
}

private fun monthTitle(month: YearMonth, locale: Locale): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "LLLL yyyy")
    return month.format(DateTimeFormatter.ofPattern(pattern, locale))
        .replaceFirstChar { it.titlecase(locale) }
}

/** Weeks of a month, with null for the days that belong to its neighbours. */
fun monthGrid(month: YearMonth, firstDay: DayOfWeek): List<List<LocalDate?>> {
    val blanks = Math.floorMod(month.atDay(1).dayOfWeek.value - firstDay.value, 7)
    val days = List<LocalDate?>(blanks) { null } + List(month.lengthOfMonth()) { month.atDay(it + 1) }
    return days.chunked(7).map { it + List(7 - it.size) { null } }
}

@Composable
private fun Day(day: LocalDate?, state: JournalState, modifier: Modifier) {
    if (day == null) {
        Box(modifier)
        return
    }
    val minutes = state.minutesByDay[day] ?: 0
    val locale = LocalLocale.current.platformLocale
    val date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
    val description = if (minutes > 0) stringResource(R.string.day_sat, date, minutesText(minutes)) else date
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .aspectRatio(1f)
            .alpha(if (day > state.today) 0.38f else 1f)
            .clearAndSetSemantics { contentDescription = description },
        Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // A longer day makes a larger dot; from 45 minutes on it is full size.
            if (minutes > 0) {
                val share = 0.62f + 0.38f * (minutes / 45f).coerceAtMost(1f)
                drawCircle(colors.primary, size.minDimension / 2 * 0.86f * share)
            }
        }
        Text(
            String.format(locale, "%d", day.dayOfMonth),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                minutes > 0 -> colors.onPrimary
                day == state.today -> colors.primary
                else -> colors.onSurface
            },
        )
    }
}

@Composable
private fun SitRow(sit: Sit, modifier: Modifier, onDelete: () -> Unit) {
    val locale = LocalLocale.current.platformLocale
    val format = remember(locale) { DateFormat.getInstanceForSkeleton("EEEMMMdjmm", locale) }
    val time = format.format(java.util.Date(sit.startEpochMs))
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 12.dp).semantics(mergeDescendants = true) { }) {
                Text(minutesText((sit.satMs / 60_000).toInt()), style = MaterialTheme.typography.bodyLarge)
                Text(
                    time,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painterResource(R.drawable.ic_delete),
                    stringResource(R.string.journal_delete, time),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
