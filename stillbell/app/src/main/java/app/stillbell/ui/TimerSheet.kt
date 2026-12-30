package app.stillbell.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.stillbell.R
import app.stillbell.core.Bell
import app.stillbell.core.Moment
import app.stillbell.core.TimerSettings
import app.stillbell.playback.BellPreview
import app.stillbell.ui.look.Page
import kotlin.math.roundToInt

/** The one place where a sit is configured. Each look opens it on the page it needs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSheet(
    first: Page,
    timer: TimerSettings,
    onChange: ((TimerSettings) -> TimerSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val preview = remember { BellPreview(context.applicationContext) }
    DisposableEffect(preview) { onDispose(preview::stop) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        TimerSheetContent(first, timer, onChange, preview::play)
    }
}

@Composable
fun TimerSheetContent(
    first: Page,
    timer: TimerSettings,
    onChange: ((TimerSettings) -> TimerSettings) -> Unit,
    onPreview: (Bell) -> Unit,
) {
    var page by rememberSaveable(first) { mutableStateOf(first) }
    BackHandler(enabled = page != first) { page = first }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
    ) {
        when (page) {
            Page.Overview -> {
                Title(stringResource(R.string.sheet_overview))
                TimerRows(timer, onOpen = { page = it })
            }
            Page.Minutes -> {
                Title(stringResource(R.string.sheet_minutes))
                MinutesPage(timer.minutes) { minutes -> onChange { it.withMinutes(minutes) } }
            }
            Page.WarmUp -> {
                Title(stringResource(R.string.sheet_warm_up), stringResource(R.string.sheet_warm_up_about))
                Choices(TimerSettings.WARM_UP_CHOICES, timer.warmUpSeconds, { warmUpText(it) }) { seconds ->
                    onChange { it.copy(warmUpSeconds = seconds) }
                }
            }
            Page.Interval -> {
                Title(stringResource(R.string.sheet_interval), stringResource(R.string.sheet_interval_about))
                Choices(
                    options = TimerSettings.INTERVAL_CHOICES.filter { it < timer.minutes },
                    selected = timer.activeInterval,
                    label = { if (it == 0) stringResource(R.string.off) else minutesText(it) },
                ) { minutes ->
                    // Choosing an interval while the bell is "none" would do nothing, so give it one.
                    onChange { it.copy(intervalMinutes = minutes, intervalBell = it.intervalBell ?: Bell.Chime) }
                }
                if (timer.activeInterval > 0) {
                    BellList(timer.intervalBell, allowNone = false, onPreview) { bell ->
                        onChange { it.withBell(Moment.Interval, bell) }
                    }
                }
            }
            Page.StartBell -> {
                Title(stringResource(R.string.sheet_start_bell))
                BellList(timer.startBell, allowNone = true, onPreview) { bell ->
                    onChange { it.withBell(Moment.Start, bell) }
                }
            }
            Page.EndBell -> {
                Title(stringResource(R.string.sheet_end_bell))
                BellList(timer.endBell, allowNone = true, onPreview) { bell ->
                    onChange { it.withBell(Moment.End, bell) }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, about: String? = null) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
        Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        if (about != null) {
            Text(
                about,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Warm-up, start bell, interval and end bell, each with its current value. */
@Composable
fun TimerRows(timer: TimerSettings, onOpen: (Page) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        ValueRow(stringResource(R.string.row_warm_up), warmUpText(timer.warmUpSeconds)) { onOpen(Page.WarmUp) }
        ValueRow(stringResource(R.string.row_start), bellText(timer.startBell)) { onOpen(Page.StartBell) }
        ValueRow(stringResource(R.string.row_interval), intervalText(timer)) { onOpen(Page.Interval) }
        ValueRow(stringResource(R.string.row_end), bellText(timer.endBell)) { onOpen(Page.EndBell) }
    }
}

@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MinutesPage(minutes: Int, onMinutes: (Int) -> Unit) {
    val description = stringResource(R.string.sheet_minutes)
    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton(onClick = { onMinutes(minutes - 1) }, enabled = minutes > TimerSettings.MIN_MINUTES) {
                Icon(painterResource(R.drawable.ic_minus), stringResource(R.string.minute_less))
            }
            Text(
                minutesText(minutes),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            IconButton(onClick = { onMinutes(minutes + 1) }, enabled = minutes < TimerSettings.MAX_MINUTES) {
                Icon(painterResource(R.drawable.ic_plus), stringResource(R.string.minute_more))
            }
        }
        // Most sits are short, so the first hour gets two thirds of the track.
        val slider = rememberSliderState(value = minutesToSlider(minutes))
        slider.value = minutesToSlider(minutes)
        Slider(
            state = slider,
            onValueChange = { onMinutes(sliderToMinutes(it)) },
            modifier = Modifier.semantics { contentDescription = description },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimerSettings.MINUTE_PRESETS.forEach { preset ->
                FilterChip(
                    selected = preset == minutes,
                    onClick = { onMinutes(preset) },
                    label = { Text(minutesText(preset)) },
                )
            }
        }
    }
}

private const val HOUR_SHARE = 0.67f

fun minutesToSlider(minutes: Int): Float =
    if (minutes <= 60) (minutes - 1) / 59f * HOUR_SHARE
    else HOUR_SHARE + (minutes - 60) / 120f * (1 - HOUR_SHARE)

fun sliderToMinutes(value: Float): Int =
    if (value <= HOUR_SHARE) 1 + (value / HOUR_SHARE * 59).roundToInt()
    else 60 + ((value - HOUR_SHARE) / (1 - HOUR_SHARE) * 24).roundToInt() * 5

@Composable
private fun Choices(options: List<Int>, selected: Int, label: @Composable (Int) -> String, onSelect: (Int) -> Unit) {
    FlowRow(
        Modifier
            .padding(horizontal = 24.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
private fun BellList(selected: Bell?, allowNone: Boolean, onPreview: (Bell) -> Unit, onSelect: (Bell?) -> Unit) {
    Column(Modifier.selectableGroup().padding(top = 8.dp)) {
        if (allowNone) BellRow(stringResource(R.string.bell_none), null, selected == null) { onSelect(null) }
        Bell.entries.forEach { bell ->
            BellRow(stringResource(bell.label), stringResource(bell.about), selected == bell) {
                onSelect(bell)
                onPreview(bell)
            }
        }
    }
}

@Composable
private fun BellRow(name: String, about: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (about != null) {
                Text(
                    about,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
