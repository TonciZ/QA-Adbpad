package jp.kaleidot725.adbpad.ui.section.top.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.ui.section.top.CommandTooltip
import jp.kaleidot725.adbpad.ui.section.top.state.FocusAction
import jp.kaleidot725.adbpad.ui.section.top.state.FocusPanel
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopState
import kotlinx.coroutines.launch
import java.awt.event.KeyEvent
import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand as Control

@Composable
fun RemoteWindow(
    state: TopState,
    onAction: (TopAction) -> Unit,
) {
    val device = state.selectedDevice
    val enabled = device?.isReady == true
    val scope = rememberCoroutineScope()
    val feedback = remember(device?.serial) { Control.entries.associateWith { Animatable(0f) } }
    val send: (Control) -> Unit = { key ->
        if (enabled) {
            onAction(TopAction.ExecuteCommand(key, device.serial))
            scope.launch {
                val depth = feedback.getValue(key)
                depth.animateTo(1f, tween(65))
                depth.animateTo(0f, spring(dampingRatio = 0.66f, stiffness = 430f))
            }
        }
    }
    var tools by remember(device?.serial) { mutableStateOf(false) }
    var inspector by remember(device?.serial) { mutableStateOf(false) }
    var editing by remember(device?.serial, state.focus.panel, inspector) { mutableStateOf(false) }
    val focus = state.focus.takeIf { it.serial == device?.serial && (it.support != null || it.message != null) }
    val inspecting = inspector && focus != null

    fun focusAction(action: FocusAction) {
        if (focus != null) onAction(TopAction.Focus(focus.serial, action))
    }
    var tabNavigation by remember { mutableStateOf(false) }
    Window(
        title = Language.remoteTitle + " · QA-Adbpad",
        icon = remember { BitmapPainter(ImageBitmap(32, 32)) },
        state = rememberWindowState(position = WindowPosition(Alignment.CenterEnd), width = 394.dp, height = 738.dp),
        alwaysOnTop = true,
        onCloseRequest = { onAction(TopAction.CloseRemote) },
        onPreviewKeyEvent = { event ->
            if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@Window false
            if ((tools || (inspecting && (editing || focus?.panel != FocusPanel.Live || focus.live == null))) &&
                event.key != Key.Escape
            ) {
                return@Window false
            }
            if (event.key == Key.Tab) tabNavigation = true
            val key =
                when (event.key.nativeKeyCode) {
                    KeyEvent.VK_UP, KeyEvent.VK_KP_UP -> Control.Up
                    KeyEvent.VK_DOWN, KeyEvent.VK_KP_DOWN -> Control.Down
                    KeyEvent.VK_LEFT, KeyEvent.VK_KP_LEFT -> Control.Left
                    KeyEvent.VK_RIGHT, KeyEvent.VK_KP_RIGHT -> Control.Right
                    KeyEvent.VK_ENTER -> if (tabNavigation) null else Control.Center
                    KeyEvent.VK_BACK_SPACE -> Control.Back
                    KeyEvent.VK_ESCAPE -> {
                        if (event.type == KeyEventType.KeyDown) onAction(TopAction.CloseRemote)
                        return@Window true
                    }
                    else -> null
                }
            if (key == null) return@Window false
            tabNavigation = false
            if (event.type == KeyEventType.KeyDown) send(key)
            true
        },
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = device?.displayName ?: Language.chooseDevice,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (device != null && device.name.isNotBlank()) device.serial else Language.remoteTitle,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (enabled) {
                    val chipColors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !tools && !inspecting,
                            colors = chipColors,
                            onClick = {
                                tools = false
                                inspector = false
                            },
                            label = { Text(Language.remoteTitle) },
                        )
                        FilterChip(
                            selected = tools,
                            colors = chipColors,
                            onClick = {
                                tools = true
                                inspector = false
                            },
                            label = { Text(Language.qa(QaLabel.Tools)) },
                        )
                        if (focus != null) {
                            FilterChip(
                                selected = inspecting,
                                colors = chipColors,
                                onClick = {
                                    tools = false
                                    inspector = true
                                },
                                label = { Text(Language.qa(QaLabel.LiveFocus)) },
                            )
                        }
                    }
                    if (focus?.live != null) {
                        OutlinedButton(
                            onClick = { focusAction(FocusAction.Stop) },
                            enabled = !focus.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(Language.qa(QaLabel.StopFocus))
                        }
                    }
                    LaunchedEffect(state.qa.recording) {
                        if (state.qa.recording) tools = false
                    }
                    QaRecordingBar(state, onAction)
                }
                val scroll = key(tools, inspecting, device?.serial, focus?.panel) { rememberScrollState() }
                LaunchedEffect(state.qa.message, state.qa.capabilities != null) {
                    if (tools && (state.qa.message != null || state.qa.busy == QaOperation.Scan)) scroll.scrollTo(0)
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).padding(end = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (enabled && inspecting && focus != null) {
                            RemoteFocus(focus, { editing = it }, ::focusAction)
                        } else if (enabled && tools) {
                            key(device?.serial) { RemoteQaTools(state, onAction) }
                        } else {
                            RemoteKeys(state, enabled, send) { feedback.getValue(it).value }
                            val colors = MaterialTheme.colorScheme
                            Text(
                                text =
                                    when {
                                        !enabled -> Language.chooseDevice
                                        state.remoteCommandFailed -> Language.remoteFailed
                                        else -> Language.remoteHint
                                    },
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.remoteCommandFailed) colors.error else colors.onSurfaceVariant,
                            )
                            if (enabled) RemoteQuickSettings(state, device.serial, onAction)
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteKeys(
    state: TopState,
    enabled: Boolean,
    send: (Control) -> Unit,
    depth: (Control) -> Float,
) {
    val accent = MaterialTheme.colorScheme.primary

    fun Modifier.pressFeedback(key: Control): Modifier =
        graphicsLayer {
            scaleX = 1f - 0.16f * depth(key)
            scaleY = scaleX
        }.drawWithContent {
            drawContent()
            val intensity = depth(key).coerceIn(0f, 1f)
            if (intensity > 0f) drawCircle(accent.copy(alpha = 0.36f * intensity))
        }

    @Composable
    fun keyButton(
        key: Control,
        label: String,
        icon: ImageVector,
        modifier: Modifier = Modifier,
    ) {
        Box(modifier) {
            CommandTooltip(label) {
                FilledTonalIconButton(
                    onClick = { send(key) },
                    enabled = enabled,
                    modifier = Modifier.size(48.dp).pressFeedback(key),
                    colors =
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                ) {
                    if (key == Control.PlayPause) {
                        Row {
                            Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp))
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                    } else {
                        Icon(icon, contentDescription = label)
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        keyButton(Control.Back, Language.tooltipBack, Icons.AutoMirrored.Filled.ArrowBack)
        keyButton(Control.Home, Language.tooltipHome, Icons.Default.Home)
        keyButton(Control.Menu, Language.remoteMenu, Icons.Default.Menu)
    }
    Box(
        modifier =
            Modifier
                .size(200.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), CircleShape)
                .padding(8.dp),
    ) {
        keyButton(Control.Up, Language.remoteUp, Icons.Default.KeyboardArrowUp, Modifier.align(Alignment.TopCenter))
        keyButton(Control.Left, Language.remoteLeft, Icons.Default.KeyboardArrowLeft, Modifier.align(Alignment.CenterStart))
        FilledIconButton(
            onClick = { send(Control.Center) },
            enabled = enabled,
            modifier = Modifier.align(Alignment.Center).size(66.dp).pressFeedback(Control.Center),
        ) { Text(Language.remoteOk, style = MaterialTheme.typography.titleMedium) }
        keyButton(Control.Right, Language.remoteRight, Icons.Default.KeyboardArrowRight, Modifier.align(Alignment.CenterEnd))
        keyButton(Control.Down, Language.remoteDown, Icons.Default.KeyboardArrowDown, Modifier.align(Alignment.BottomCenter))
    }
    if (state.remoteHasVolume) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            keyButton(Control.VolumeDown, Language.tooltipVolumeDown, Icons.AutoMirrored.Filled.VolumeDown)
            keyButton(Control.VolumeMute, Language.tooltipVolumeMute, Icons.AutoMirrored.Filled.VolumeOff)
            keyButton(Control.VolumeUp, Language.tooltipVolumeUp, Icons.AutoMirrored.Filled.VolumeUp)
        }
    }
    if (state.playbackKeys.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (Control.Rewind in state.playbackKeys) {
                keyButton(Control.Rewind, Language.remoteRewind, Icons.Default.FastRewind)
            }
            if (Control.PlayPause in state.playbackKeys) {
                keyButton(Control.PlayPause, Language.remotePlayPause, Icons.Default.PlayArrow)
            }
            if (Control.FastForward in state.playbackKeys) {
                keyButton(Control.FastForward, Language.remoteFastForward, Icons.Default.FastForward)
            }
        }
    }
}
