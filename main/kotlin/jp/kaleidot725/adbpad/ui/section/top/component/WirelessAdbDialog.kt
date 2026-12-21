package jp.kaleidot725.adbpad.ui.section.top.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.usecase.device.PairDeviceUseCase
import jp.kaleidot725.adbpad.ui.component.button.FloatingDialog
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopState

@Composable
fun WirelessAdbDialog(
    state: TopState,
    onAction: (TopAction) -> Unit,
) {
    val initial = state.dialogTarget
    val editing = state.editingSavedDevice != null
    val loading = state.wirelessAdbLoading
    val dismiss = { onAction(TopAction.CloseWirelessAdb) }
    var host by remember(initial) { mutableStateOf(initial.host) }
    var port by remember(initial) { mutableStateOf(initial.port.toString()) }
    var name by remember(initial) { mutableStateOf(state.dialogName) }
    var pairing by remember { mutableStateOf(false) }
    var pairPort by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var showHelp by remember { mutableStateOf(false) }
    var reconnect by remember(state.reconnectTarget) {
        mutableStateOf(if (editing) initial == state.reconnectTarget else !state.reconnectTarget.isValid)
    }
    val activePort = if (pairing) pairPort else port
    val target = WirelessAdbTarget.fromFields(host, activePort)
    val usb = state.selectedDevice?.takeIf { it.isReady && it.isUsb && !editing }

    LaunchedEffect(state.usbAddress) {
        state.usbAddress?.let { host = it }
    }
    LaunchedEffect(state.paired) {
        if (state.paired) {
            pairing = false
            pairPort = ""
            if (!editing && port == WirelessAdbTarget.DEFAULT_PORT.toString()) port = ""
        }
    }

    FloatingDialog(onDismiss = dismiss, modifier = Modifier.width(520.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editing) Language.wirelessAdbEditTitle else Language.wirelessAdbTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!pairing) {
                    Text(
                        Language.wirelessAdbHelpTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { showHelp = !showHelp }.padding(vertical = 8.dp),
                    )
                }
                TextButton(onClick = dismiss) { Text(Language.close) }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .selectableGroup(),
            ) {
                listOf(false, true).forEach { pairTab ->
                    val selected = pairing == pairTab
                    Tab(
                        selected = selected,
                        enabled = !loading,
                        onClick = {
                            pairing = pairTab
                            code = ""
                        },
                        modifier =
                            Modifier
                                .weight(1f)
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                        selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                        text = { Text(if (pairTab) Language.wirelessAdbPair else Language.wirelessAdbConnect) },
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(if (pairing) Language.pairAdbHint else Language.directAdbHint, style = MaterialTheme.typography.bodySmall)
                if (usb != null) {
                    TextButton(onClick = { onAction(TopAction.ReadUsbAddress(usb)) }, enabled = !loading) {
                        Text(Language.useUsbAddress + " · " + usb.displayName, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!pairing && showHelp) Text(Language.wirelessAdbHelp, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { input ->
                            val parsed = WirelessAdbTarget.parse(input, 0)
                            if (parsed.isValid && (!input.startsWith(host) || input.length > host.length + 1)) {
                                host = parsed.host
                                if (pairing) pairPort = parsed.port.toString() else port = parsed.port.toString()
                            } else {
                                host = input.trim().removePrefix("adb connect ")
                            }
                        },
                        label = { Text(Language.wirelessAdbHost) },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.weight(1.5f),
                    )
                    OutlinedTextField(
                        value = activePort,
                        onValueChange = { if (pairing) pairPort = it else port = it },
                        label = { Text(if (pairing) Language.pairingPort else Language.wirelessAdbPort) },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (host.isNotBlank() && activePort.isNotBlank() && target == null) {
                    Text(Language.invalidEndpoint, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (pairing) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.trim() },
                        label = { Text(Language.wirelessAdbPairingCode) },
                        singleLine = true,
                        enabled = !loading,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(Language.wirelessAdbDeviceName) },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.toggleable(reconnect, enabled = !loading, role = Role.Checkbox) { reconnect = it },
                    ) {
                        Checkbox(checked = reconnect, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                        Text(Language.autoReconnect, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.wirelessAdbStatus.isNotEmpty()) {
                Text(
                    text = state.wirelessAdbStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.wirelessAdbFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (pairing) {
                Button(
                    onClick = {
                        if (target != null) onAction(TopAction.PairWirelessAdb(target, code))
                        code = ""
                    },
                    enabled = target != null && PairDeviceUseCase.validCode(code) && !loading,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(Language.wirelessAdbPair) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing) {
                        TextButton(onClick = { onAction(TopAction.RemoveSavedDevice) }, enabled = !loading) {
                            Text(Language.delete, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (target != null && state.devices.any { it.serial == target.serial }) {
                        TextButton(onClick = { onAction(TopAction.DisconnectWirelessAdb(target)) }, enabled = !loading) {
                            Text(Language.wirelessAdbDisconnect)
                        }
                    }
                    Button(
                        onClick = { if (target != null) onAction(TopAction.ConnectWirelessAdb(target, name, reconnect)) },
                        enabled = target != null && !loading,
                        modifier = Modifier.weight(1f),
                    ) { Text(Language.wirelessAdbConnect) }
                    OutlinedButton(
                        onClick = { if (target != null) onAction(TopAction.SaveWirelessDevice(target, name, reconnect)) },
                        enabled = target != null && !loading,
                        modifier = Modifier.weight(1f),
                    ) { Text(Language.save) }
                }
            }
        }
    }
}
