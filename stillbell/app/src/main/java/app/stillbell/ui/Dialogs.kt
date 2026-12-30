package app.stillbell.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.stillbell.R
import java.time.LocalTime

@Composable
fun EndDialog(satMs: Long, onKeep: () -> Unit, onDiscard: () -> Unit, onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text(stringResource(R.string.end_title)) },
        text = { Text(stringResource(R.string.end_text, minutesText((satMs / 60_000).toInt()))) },
        confirmButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.end_keep)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.end_discard)) }
                TextButton(onClick = onContinue) { Text(stringResource(R.string.end_continue)) }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(time: LocalTime, onChoose: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(LocalContext.current))
    // A phone on its side has no room for the clock face.
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val roomy = height > TimePickerDialogDefaults.MinHeightForTimePicker + 160.dp
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_time)) },
        confirmButton = {
            TextButton(onClick = { onChoose(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        if (roomy) TimePicker(state) else TimeInput(state)
    }
}

/** A silent timer is the one failure nobody notices until it is too late, so say it up front. */
@Composable
fun MutedNotice() {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
        Surface(
            Modifier.padding(top = 60.dp, start = 24.dp, end = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.inverseSurface,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_volume_off), contentDescription = null, Modifier.size(20.dp))
                Text(
                    stringResource(R.string.muted),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}
