package jp.kaleidot725.adbpad.ui.section.top.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import jp.kaleidot725.adbpad.domain.model.command.FocusNode
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.ui.section.top.state.FocusAction
import jp.kaleidot725.adbpad.ui.section.top.state.FocusPanel
import jp.kaleidot725.adbpad.ui.section.top.state.FocusState
import java.awt.Desktop
import java.text.SimpleDateFormat
import java.util.Date

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Detail(node: FocusNode) {
    Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f), shape = MaterialTheme.shapes.medium) {
        SelectionContainer {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(node.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Hint(node.details())
            }
        }
    }
}

@Composable
internal fun RemoteFocus(
    state: FocusState,
    editing: (Boolean) -> Unit,
    run: (FocusAction) -> Unit,
) {
    val live = state.live
    val enabled = !state.busy
    val support = state.support
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.message?.let { Text(Language.qa(it), color = MaterialTheme.colorScheme.error) }
    if (live == null) {
        if (support == null) {
            if (state.message != null) OutlinedButton({ run(FocusAction.Retry) }, enabled = enabled) { Text(Language.qa(QaLabel.Refresh)) }
            return
        }
        Text(Language.qa(QaLabel.Highlight), style = MaterialTheme.typography.titleMedium)
        Hint(Language.qa(QaLabel.LiveHint))
        Hint(Language.qa(if (support.installed) QaLabel.ExistingFocus else QaLabel.Consent))
        Button(onClick = { run(FocusAction.Start) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(Language.qa(if (support.installed) QaLabel.StartFocus else QaLabel.InstallFocus))
        }
        return
    }
    state.file?.let { file ->
        SelectionContainer { Hint(file.absolutePath) }
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            TextButton({ runCatching { Desktop.getDesktop().open(file.parentFile) } }) { Text(Language.logOpenFolder) }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable
        fun mode(
            panel: FocusPanel,
            label: QaLabel,
        ) {
            TextButton({ run(FocusAction.Show(panel)) }, enabled = enabled && panel != state.panel) {
                Text(Language.qa(label), style = MaterialTheme.typography.labelMedium)
            }
        }
        mode(FocusPanel.Live, QaLabel.Tracking)
        if (live.history.isNotEmpty()) mode(FocusPanel.History, QaLabel.ViewHistory)
        if (live.hasRoot) {
            mode(FocusPanel.Tree, QaLabel.Tree)
            mode(FocusPanel.Scan, QaLabel.ScanFocus)
        }
    }
    when (state.panel) {
        FocusPanel.Live -> {
            val node = live.focus
            if (live.active && node != null) {
                Detail(node)
                Hint(Language.qa(QaLabel.LiveHint))
            } else {
                Hint(Language.qa(QaLabel.WaitingFocus))
            }
        }
        FocusPanel.History -> {
            val format = remember { SimpleDateFormat("HH:mm:ss.SSS") }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp)) {
                items(live.history.asReversed(), key = { it.sequence }) { node ->
                    var expanded by remember { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 6.dp)) {
                        Hint("#${node.sequence} · ${format.format(Date(node.time))} · ${node.bounds}")
                        Text(node.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        if (expanded) Detail(node)
                    }
                    HorizontalDivider()
                }
            }
            if (live.history.size > 1) TextButton({ run(FocusAction.Clear) }, enabled = enabled) { Text(Language.qa(QaLabel.ClearFocus)) }
        }
        FocusPanel.Tree, FocusPanel.Scan -> FocusTree(state, editing, run)
    }
    if (state.capture && live.active && !live.preview) {
        HorizontalDivider()
        Button({ run(FocusAction.Save) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(Language.qa(QaLabel.FocusZip)) }
        Hint(Language.qa(QaLabel.FocusPrivacy))
    }
}

@Composable
private fun FocusTree(
    state: FocusState,
    editing: (Boolean) -> Unit,
    run: (FocusAction) -> Unit,
) {
    val tree = state.tree ?: return
    val scan = state.panel == FocusPanel.Scan
    var query by remember(state.panel) { mutableStateOf("") }
    val findings = remember(tree) { state.findings.groupBy { it.index } }
    val rows =
        remember(tree, query, scan) {
            tree.nodes.indices.filter { index ->
                val item = tree.nodes[index]
                (!scan || index in findings) && (query.isBlank() || item.details().contains(query, ignoreCase = true))
            }
        }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${Language.qa(QaLabel.Nodes)}  ${rows.size} / ${tree.nodes.size}", style = MaterialTheme.typography.titleSmall)
        TextButton({ run(FocusAction.Show(state.panel)) }, enabled = !state.busy) { Text(Language.tooltipRefresh) }
    }
    if (tree.truncated) Hint(Language.qa(QaLabel.Clip))
    if (scan) Hint("${Language.qa(QaLabel.Review)} · ${state.findings.size}")
    if (rows.isNotEmpty() || query.isNotBlank()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(Language.qa(QaLabel.FindNode)) },
            modifier = Modifier.fillMaxWidth().onFocusChanged { editing(it.isFocused) },
            singleLine = true,
        )
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
        items(rows, key = { it }) { index ->
            val node = tree.nodes[index]
            var expanded by remember(tree, state.panel) { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        expanded = !expanded
                        if (expanded && node.onScreen(tree) && !state.busy) run(FocusAction.Mark(index, node.signature))
                    }.padding(start = if (scan) 0.dp else (node.depth.coerceAtMost(7) * 5).dp, top = 6.dp, bottom = 6.dp),
            ) {
                val parent = if (node.parent < 0) "" else " ← #${node.parent}"
                Hint("#$index$parent · ${node.role.substringAfterLast('.')}")
                Text(node.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (scan) {
                    findings[index]?.forEach {
                        Text(Language.qa(it.issue), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (expanded) {
                    Detail(node)
                    if (node.onScreen(tree)) {
                        OutlinedButton(
                            { run(FocusAction.Mark(index, node.signature)) },
                            enabled = !state.busy,
                        ) { Text(Language.qa(QaLabel.Mark)) }
                    }
                }
            }
            HorizontalDivider()
        }
    }
}
