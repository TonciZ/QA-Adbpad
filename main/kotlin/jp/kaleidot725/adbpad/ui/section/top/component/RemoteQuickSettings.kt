package jp.kaleidot725.adbpad.ui.section.top.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.SettingsPage
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopState

@Composable
internal fun RemoteQuickSettings(
    state: TopState,
    serial: String,
    onAction: (TopAction) -> Unit,
) {
    val settings = state.remoteSettings?.takeIf { it.serial == serial }
    val enabled = !state.settingsBusy
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Language.remoteQuickSettings, style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { onAction(TopAction.RefreshRemoteSettings(serial)) }, enabled = enabled) {
                if (state.settingsBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = Language.tooltipRefresh, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (state.settingsFailed) {
            Text(Language.remoteSettingsError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (settings == null) return@Column
        settings.toggles.forEach { (toggle, checked) ->
            val label =
                when (toggle) {
                    AccessibilityToggle.ScreenReader -> settings.reader?.name ?: return@forEach
                    AccessibilityToggle.HighContrast -> Language.remoteContrast
                    AccessibilityToggle.Inversion -> Language.remoteInversion
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .toggleable(checked, enabled = enabled, role = Role.Switch) {
                            onAction(TopAction.SetAccessibility(serial, toggle, it))
                        },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = checked, onCheckedChange = null, enabled = enabled)
            }
        }
        settings.pages.keys.chunked(2).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { page ->
                    val label =
                        when (page) {
                            SettingsPage.Accessibility -> Language.remoteAccessibility
                            SettingsPage.Captions -> Language.remoteCaptions
                            SettingsPage.Network -> Language.remoteNetwork
                            SettingsPage.Developer -> Language.remoteDeveloper
                        }
                    OutlinedButton(
                        onClick = { onAction(TopAction.OpenSettingsPage(serial, page)) },
                        enabled = enabled,
                        contentPadding = PaddingValues(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
