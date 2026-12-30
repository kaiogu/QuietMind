package app.stillbell.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stillbell.R
import app.stillbell.health.HealthStatus
import app.stillbell.ui.look.LookId
import java.time.LocalTime

/** Only ever asked for on versions that know it; older ones always allow notifications. */
@SuppressLint("InlinedApi")
private const val NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    openPrivacy: () -> Unit,
    model: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askPermission = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted -> model.setSharing(granted.containsAll(model.permissions)) }
    val activity = LocalActivity.current
    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // A phone without this settings page. The switch stays off, which is the truth.
        }
    }
    val openNotificationSettings = {
        open(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
    val askNotifications = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        model.refresh()
        // Android stops asking after the second no. From then on only the settings page helps.
        val mayAskAgain = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, NOTIFICATIONS)
        if (!granted && !mayAskAgain) openNotificationSettings()
    }
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    SettingsScreen(
        state = state ?: return,
        onBack = onBack,
        onLook = model::setLook,
        onDoNotDisturb = { on ->
            model.setDoNotDisturb(on)
            if (on && state?.doNotDisturbAccess == DndAccess.NotYet) {
                open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        },
        onReminder = { on ->
            model.setReminder(on)
            if (on && !model.mayNotify) {
                val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (granted) openNotificationSettings() else askNotifications.launch(NOTIFICATIONS)
            }
        },
        onReminderTime = model::setReminderTime,
        onSharing = { on -> if (on) askPermission.launch(model.permissions) else model.setSharing(false) },
        onInstall = { open(model.installIntent) },
        openPrivacy = openPrivacy,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    onBack: () -> Unit,
    onLook: (LookId) -> Unit,
    onDoNotDisturb: (Boolean) -> Unit,
    onReminder: (Boolean) -> Unit,
    onReminderTime: (LocalTime) -> Unit,
    onSharing: (Boolean) -> Unit,
    onInstall: () -> Unit,
    openPrivacy: () -> Unit,
) {
    SecondaryPage(stringResource(R.string.settings), onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 24.dp)) {
            Section(stringResource(R.string.settings_look))
            Column(Modifier.selectableGroup()) {
                LookId.entries.forEach { look ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(state.look == look, role = Role.RadioButton) { onLook(look) }
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.look == look, onClick = null)
                        Labels(stringResource(look.label), stringResource(look.about), Modifier.padding(start = 16.dp))
                    }
                }
            }
            Section(stringResource(R.string.settings_sitting))
            if (state.doNotDisturbAccess != DndAccess.Unsupported) {
                val allowed = state.doNotDisturbAccess == DndAccess.Allowed
                SwitchRow(
                    stringResource(R.string.dnd),
                    stringResource(if (allowed) R.string.dnd_about else R.string.dnd_ask),
                    state.doNotDisturb,
                    onDoNotDisturb,
                )
            }
            SwitchRow(
                stringResource(R.string.reminder), stringResource(R.string.reminder_about), state.reminder, onReminder,
            )
            if (state.reminder) ReminderTimeRow(state.reminderTime, onReminderTime)
            Section(stringResource(R.string.settings_health))
            HealthRow(state, onSharing, onInstall)
            Section(stringResource(R.string.settings_about))
            Labels(
                stringResource(R.string.privacy),
                stringResource(R.string.privacy_summary),
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = openPrivacy)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            )
            Labels(
                stringResource(R.string.credits),
                stringResource(R.string.credits_text),
                Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Labels(title, about, Modifier.weight(1f).padding(end = 16.dp))
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun ReminderTimeRow(time: LocalTime, onChange: (LocalTime) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Labels(
        stringResource(R.string.reminder_time),
        timeText(time),
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { choosing = true }
            .padding(horizontal = 24.dp, vertical = 14.dp),
    )
    if (choosing) {
        ReminderTimeDialog(
            time,
            onChoose = {
                choosing = false
                onChange(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun HealthRow(state: SettingsState, onSharing: (Boolean) -> Unit, onInstall: () -> Unit) {
    val title = stringResource(R.string.health_connect)
    when (state.health) {
        HealthStatus.Ready ->
            SwitchRow(title, stringResource(R.string.health_connect_about), state.sharing, onSharing)
        HealthStatus.NeedsUpdate -> Labels(
            title,
            stringResource(R.string.health_connect_update),
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onInstall)
                .padding(horizontal = 24.dp, vertical = 14.dp),
        )
        HealthStatus.Unsupported -> Labels(
            title,
            stringResource(R.string.health_connect_unsupported),
            Modifier.alpha(0.6f).padding(horizontal = 24.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun Labels(title: String, about: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    SecondaryPage(stringResource(R.string.privacy), onBack) { padding ->
        Text(
            stringResource(R.string.privacy_text, stringResource(R.string.app_name)),
            Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
