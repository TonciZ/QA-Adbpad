package jp.kaleidot725.adbpad.ui.section.top

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.command.NavigationStep
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.domain.usecase.command.QaToolsUseCase
import jp.kaleidot725.adbpad.ui.section.top.state.QaState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

internal class QaSession(
    val device: Device,
    private val tools: QaToolsUseCase,
    private val devices: () -> List<Device>,
    private val settingsLock: Mutex,
    private val refresh: suspend () -> Unit,
) {
    val state = MutableStateFlow(QaState(serial = device.serial))
    private val lock = Mutex()

    @Volatile private var stop: CompletableDeferred<Unit>? = null

    @Volatile private var replay: Job? = null
    private var lastKey = 0L

    @Volatile private var closed = false

    fun close() {
        closed = true
        replay?.cancel()
        stop?.complete(Unit)
    }

    @Synchronized
    fun keySent(
        key: DeviceControlCommand,
        time: Long,
    ) {
        if (key !in NavigationStep.allowed || !state.value.recording || time < lastKey) return
        val wait = if (state.value.steps.isEmpty()) 0 else ((time - lastKey) / 1_000_000L).coerceIn(80, 5000)
        lastKey = time
        state.update {
            if (it.recording &&
                it.steps.size < NavigationStep.LIMIT
            ) {
                it.copy(steps = it.steps + NavigationStep(key, wait))
            } else {
                it
            }
        }
    }

    private fun result(
        message: QaLabel = QaLabel.Done,
        detail: String = "",
        file: File? = null,
    ) {
        state.update { it.copy(message = message, detail = detail, file = file) }
    }

    suspend fun perform(action: QaOperation) {
        if (action == QaOperation.StopVideo) {
            stop?.complete(Unit)
            return
        }
        if (action == QaOperation.StopReplay) {
            replay?.cancel()
            return
        }
        if (closed || !lock.tryLock()) return
        try {
            if (state.value.recording && action != QaOperation.StopSequence) return
            state.update { it.copy(busy = action, message = null, detail = "", file = null) }
            execute(action)
        } catch (_: TimeoutCancellationException) {
            failed(action)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed(action)
        } finally {
            replay = null
            stop = null
            state.update { it.copy(busy = null, video = false) }
            lock.unlock()
        }
    }

    private fun failed(action: QaOperation) {
        state.update {
            val caps = it.capabilities
            it.copy(
                capabilities =
                    when (action) {
                        QaOperation.Scan -> null
                        QaOperation.StartVideo -> caps?.copy(video = false)
                        QaOperation.Evidence -> caps?.copy(evidence = false)
                        QaOperation.Inspect -> caps?.copy(focus = false)
                        QaOperation.Motion -> caps?.copy(display = caps.display.copy(animations = emptyList()))
                        is QaOperation.Font -> caps?.copy(display = caps.display.copy(font = null))
                        is QaOperation.Restart -> caps?.copy(apps = caps.apps - action.component)
                        else -> caps
                    },
                link = if (action is QaOperation.Resolve) action.uri else it.link,
                handlers = if (action is QaOperation.Launch || action is QaOperation.Resolve) emptyList() else it.handlers,
                message = QaLabel.Failed,
            )
        }
    }

    private suspend fun execute(action: QaOperation) {
        if (action == QaOperation.Scan) {
            val caps = settingsLock.withLock { tools.scan(device) }
            val profile = tools.profiles.load(caps.identity)
            val peers =
                devices().filter {
                    it.isReady &&
                        it.serial != device.serial &&
                        tools.isPeer(it, caps.identity)
                }
            state.value = QaState(device.serial, caps, profile, peers, busy = action)
            return
        }

        val caps = checkNotNull(state.value.capabilities)
        val profile = state.value.profile
        check(tools.identity(device) == caps.identity && !closed)
        when (action) {
            QaOperation.Evidence -> {
                check(caps.evidence)
                result(QaLabel.Saved, file = tools.capture.evidence(device))
            }
            QaOperation.Inspect -> {
                check(caps.focus)
                val node = settingsLock.withLock { tools.capture.focused(device) }
                if (node == null) {
                    state.update { it.copy(capabilities = caps.copy(focus = false)) }
                    result(QaLabel.NoFocus)
                } else {
                    result(QaLabel.Focus, node)
                }
            }
            QaOperation.StartVideo -> {
                check(caps.video)
                val signal = CompletableDeferred<Unit>()
                stop = signal
                if (closed) return
                val file = tools.capture.video(device, signal) { state.update { it.copy(video = true) } }
                result(QaLabel.Saved, file = file)
            }
            QaOperation.StartSequence -> {
                check(caps.navigation)
                synchronized(this) {
                    lastKey = System.nanoTime()
                    state.update { it.copy(recording = true, steps = emptyList()) }
                }
            }
            QaOperation.StopSequence -> {
                val steps =
                    synchronized(this) {
                        state.update { it.copy(recording = false) }
                        state.value.steps
                    }
                if (steps.isNotEmpty()) {
                    val updated = profile.copy(steps = steps)
                    tools.profiles.save(caps.identity, updated)
                    state.update { it.copy(profile = updated) }
                    result(QaLabel.Saved)
                }
            }
            is QaOperation.Replay -> {
                check(caps.navigation && tools.canNavigate(device))
                val targets = mutableListOf(device)
                if (action.secondSerial != null) {
                    val other = state.value.peers.single { it.serial == action.secondSerial }
                    check(other in devices() && tools.canNavigate(other) && tools.identity(other) != caps.identity)
                    targets += other
                }
                replay = currentCoroutineContext().job
                tools.replay(targets, profile.steps) { !closed && devices().containsAll(targets) }
                result(detail = targets.joinToString(" + ") { it.displayName })
            }
            is QaOperation.Resolve -> {
                val handlers = tools.resolve(device, action.uri)
                state.update { it.copy(link = action.uri, handlers = handlers) }
            }
            is QaOperation.Launch -> {
                check(action.uri == state.value.link && action.component in state.value.handlers)
                tools.launch(device, action.component, action.uri)
                result(detail = action.component.substringBefore('/'))
            }
            is QaOperation.Restart -> {
                check(action.component in caps.apps)
                tools.launch(device, action.component)
                result(detail = action.component.substringBefore('/'))
            }
            QaOperation.Save, QaOperation.Restore, QaOperation.Motion, is QaOperation.Font -> {
                settingsLock.withLock {
                    when (action) {
                        QaOperation.Save -> {
                            val snapshot = tools.snapshot(device)
                            tools.profiles.save(caps.identity, profile.copy(snapshot = snapshot))
                        }
                        QaOperation.Restore -> tools.restore(device, checkNotNull(profile.snapshot))
                        QaOperation.Motion -> tools.motion(device, caps, profile)
                        is QaOperation.Font -> {
                            check(caps.display.font != null)
                            tools.font(device, action.scale)
                        }
                        else -> error("Invalid operation")
                    }
                    val display = tools.display(device)
                    val updated = tools.profiles.load(caps.identity)
                    state.update { it.copy(profile = updated, capabilities = caps.copy(display = display)) }
                }
                if (action == QaOperation.Restore) refresh()
                result()
            }
            QaOperation.Scan, QaOperation.StopVideo, QaOperation.StopReplay -> Unit
        }
    }
}
