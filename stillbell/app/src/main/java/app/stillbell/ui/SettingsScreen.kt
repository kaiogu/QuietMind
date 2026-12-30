package app.stillbell.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.stillbell.R
import app.stillbell.health.HealthStatus
import app.stillbell.ui.look.LookId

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
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    SettingsScreen(
        state = state ?: return,
        onBack = onBack,
        onLook = model::setLook,
        onSharing = { on -> if (on) askPermission.launch(model.permissions) else model.setSharing(false) },
        onInstall = {
            try {
                context.startActivity(model.installIntent)
            } catch (_: ActivityNotFoundException) {
                // No Play Store on this phone; the row already explains what is missing.
            }
        },
        openPrivacy = openPrivacy,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    onBack: () -> Unit,
    onLook: (LookId) -> Unit,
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
private fun HealthRow(state: SettingsState, onSharing: (Boolean) -> Unit, onInstall: () -> Unit) {
    val title = stringResource(R.string.health_connect)
    when (state.health) {
        HealthStatus.Ready -> Row(
            Modifier
                .fillMaxWidth()
                .toggleable(state.sharing, role = Role.Switch, onValueChange = onSharing)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Labels(title, stringResource(R.string.health_connect_about), Modifier.weight(1f).padding(end = 16.dp))
            Switch(checked = state.sharing, onCheckedChange = null)
        }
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
            stringResource(R.string.privacy_text),
            Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
