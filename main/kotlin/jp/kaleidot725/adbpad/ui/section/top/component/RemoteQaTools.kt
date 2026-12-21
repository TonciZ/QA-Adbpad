package jp.kaleidot725.adbpad.ui.section.top.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.NavigationStep
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.domain.usecase.command.QaToolsUseCase
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopState
import kotlinx.coroutines.delay
import java.awt.Desktop
import java.text.DateFormat
import java.util.Date

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(label: QaLabel) {
    HorizontalDivider(Modifier.padding(vertical = 5.dp))
    Text(Language.qa(label), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Action(
    title: QaLabel,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    click: () -> Unit,
) {
    FilledTonalButton(
        onClick = click,
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(Language.qa(title), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Options(
    items: List<String>,
    selected: String,
    name: (String) -> String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (selected.isBlank()) Language.qa(QaLabel.Choose) else name(selected), textAlign = TextAlign.Center)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            items.forEach { item ->
                DropdownMenuItem(text = { Text(name(item)) }, onClick = {
                    expanded = false
                    onSelect(item)
                })
            }
        }
    }
}

@Composable
internal fun QaRecordingBar(
    state: TopState,
    onAction: (TopAction) -> Unit,
) {
    val qa = state.qa
    if (qa.serial != state.selectedDevice?.serial) return
    val stop =
        when {
            qa.video -> QaLabel.StopVideo to QaOperation.StopVideo
            qa.recording -> QaLabel.StopKeys to QaOperation.StopSequence
            qa.busy is QaOperation.Replay -> QaLabel.Stop to QaOperation.StopReplay
            else -> return
        }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        if (qa.video) Label(Language.qa(QaLabel.Recording))
        if (qa.recording) Label("${Language.qa(QaLabel.Keys)}  ${qa.steps.size}/${NavigationStep.LIMIT}")
        Action(stop.first, true) { onAction(TopAction.RunQa(qa.serial, stop.second)) }
    }
}

@Composable
internal fun RemoteQaTools(
    state: TopState,
    onAction: (TopAction) -> Unit,
) {
    val qa = state.qa
    val caps = qa.capabilities
    val serial = state.selectedDevice?.serial ?: return
    val ready = qa.busy == null && !qa.recording && !state.settingsBusy

    fun run(action: QaOperation) = onAction(TopAction.RunQa(serial, action))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (qa.serial != serial || qa.busy == QaOperation.Scan) {
            Label(Language.qa(QaLabel.Checking))
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        if (qa.busy != null && !qa.video && qa.busy != QaOperation.StartSequence) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (qa.message != null) {
            Text(
                Language.qa(qa.message),
                color =
                    if (qa.message ==
                        QaLabel.Failed
                    ) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
            if (qa.detail.isNotBlank()) SelectionContainer { Label(qa.detail) }
            qa.file?.let { file ->
                SelectionContainer { Label(file.absolutePath) }
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    TextButton(onClick = { runCatching { Desktop.getDesktop().open(file.parentFile) } }) { Text(Language.logOpenFolder) }
                }
            }
        }
        if (caps == null) {
            Label(Language.qa(QaLabel.CheckHint))
            Action(QaLabel.Scan, ready, Modifier.fillMaxWidth()) { run(QaOperation.Scan) }
            return@Column
        }
        val focus = caps.focus && state.focus.live == null && state.remoteSettings?.toggles?.get(AccessibilityToggle.ScreenReader) != true
        if (caps.evidence || focus || caps.video) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (caps.evidence) Action(QaLabel.Evidence, ready, Modifier.weight(1f)) { run(QaOperation.Evidence) }
                if (focus) Action(QaLabel.Focus, ready, Modifier.weight(1f)) { run(QaOperation.Inspect) }
            }
            if (caps.evidence) Label(Language.qa(QaLabel.EvidenceHint))
            if (caps.video && !qa.video) Action(QaLabel.Video, ready, Modifier.fillMaxWidth()) { run(QaOperation.StartVideo) }
        }
        if (caps.navigation) {
            Section(QaLabel.Navigation)
            val steps = qa.profile.steps
            val playable = QaToolsUseCase.validSteps(steps)
            if (playable) {
                Label(
                    "${Language.qa(QaLabel.Keys)}  ${steps.size} · " + steps.take(8).joinToString(" › ") { it.key.name } +
                        if (steps.size > 8) " …" else "",
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!qa.recording) {
                    Action(QaLabel.Record, ready, Modifier.weight(1f)) {
                        run(QaOperation.StartSequence)
                    }
                }
                if (playable &&
                    qa.busy !is QaOperation.Replay
                ) {
                    Action(QaLabel.Play, ready, Modifier.weight(1f)) { run(QaOperation.Replay()) }
                }
            }
            val peers = qa.peers.filter { it in state.devices }
            if (playable && peers.isNotEmpty()) {
                var other by remember(peers) { mutableStateOf(peers.first().serial) }
                Label(Language.qa(QaLabel.CompareWith))
                Options(
                    peers.map {
                        it.serial
                    },
                    other,
                    { id -> peers.first { it.serial == id }.let { if (it.name.isBlank()) id else "${it.name} · $id" } },
                ) {
                    other =
                        it
                }
                Action(QaLabel.Compare, ready, Modifier.fillMaxWidth()) { run(QaOperation.Replay(other)) }
            }
        }
        val display = caps.display
        if (display.font != null || display.animations.isNotEmpty() || caps.accessibility) {
            Section(QaLabel.Snapshot)
            if (display.font != null) {
                Label("${Language.qa(QaLabel.Font)} · ${display.font}×")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    QaToolsUseCase.fonts.forEach { size ->
                        OutlinedButton(
                            onClick = { run(QaOperation.Font(size)) },
                            enabled =
                                ready && display.font?.toFloatOrNull() != size.toFloat(),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(3.dp),
                        ) {
                            Text("$size×")
                        }
                    }
                }
            }
            if (display.animations.isNotEmpty()) {
                val label =
                    when {
                        !display.reduced -> QaLabel.MotionOff
                        qa.profile.motionBackup.isEmpty() -> QaLabel.EnableMotion
                        else -> QaLabel.MotionOn
                    }
                Action(label, ready, Modifier.fillMaxWidth()) { run(QaOperation.Motion) }
            }
            Label(Language.qa(QaLabel.SnapshotHint))
            val saved = qa.profile.snapshot
            if (saved != null) Label(DateFormat.getDateTimeInstance().format(Date(saved.savedAt)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Action(QaLabel.Save, ready, Modifier.weight(1f)) { run(QaOperation.Save) }
                if (saved != null &&
                    saved.reader == state.remoteSettings?.reader?.name &&
                    state.remoteSettings
                        ?.toggles
                        ?.keys
                        .orEmpty()
                        .containsAll(saved.toggles.keys) &&
                    (saved.display.font == null || display.font != null) &&
                    (saved.display.animations.isEmpty() || display.animations.isNotEmpty())
                ) {
                    Action(QaLabel.Restore, ready, Modifier.weight(1f)) { run(QaOperation.Restore) }
                }
            }
        }
        if (caps.apps.isNotEmpty() || caps.links) Section(QaLabel.Apps)
        if (caps.apps.isNotEmpty()) {
            var target by remember(caps.apps) { mutableStateOf("") }
            Options(caps.apps, target, { it.substringBefore('/') }) { target = it }
            if (target.isNotEmpty()) Action(QaLabel.Restart, ready, Modifier.fillMaxWidth()) { run(QaOperation.Restart(target)) }
        }
        if (caps.links) {
            var uri by remember(serial) { mutableStateOf(qa.link) }
            OutlinedTextField(value = uri, onValueChange = {
                uri = it.take(2048)
            }, label = { Text(Language.qa(QaLabel.Link)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val link = uri.trim()
            LaunchedEffect(link, ready) {
                if (link.isNotEmpty() && ready && link != qa.link) {
                    delay(450)
                    run(QaOperation.Resolve(link))
                }
            }
            if (link.isNotEmpty() && link == qa.link) {
                if (qa.handlers.isEmpty()) {
                    Label(Language.qa(QaLabel.NoHandler))
                } else {
                    var handler by remember(link, qa.handlers) { mutableStateOf(qa.handlers.first()) }
                    Options(qa.handlers, handler, { it.substringBefore('/') }) { handler = it }
                    Action(QaLabel.Launch, ready, Modifier.fillMaxWidth()) { run(QaOperation.Launch(link, handler)) }
                }
            }
        }
        if (!caps.navigation &&
            !caps.evidence &&
            !caps.video &&
            !focus &&
            !caps.links &&
            !caps.accessibility &&
            caps.apps.isEmpty() &&
            display.font == null &&
            display.animations.isEmpty()
        ) {
            Label(Language.qa(QaLabel.Empty))
        }
        TextButton(onClick = { run(QaOperation.Scan) }, enabled = ready) { Text(Language.qa(QaLabel.Refresh)) }
    }
}
