package jp.kaleidot725.adbpad.ui.section.top

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.command.FocusScanner
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.domain.usecase.command.FocusUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.QaCapture
import jp.kaleidot725.adbpad.ui.section.top.state.FocusAction
import jp.kaleidot725.adbpad.ui.section.top.state.FocusPanel
import jp.kaleidot725.adbpad.ui.section.top.state.FocusState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class FocusTracker(
    val device: Device,
    private val useCase: FocusUseCase,
    private val capture: QaCapture,
    private val lock: Mutex,
    private val publish: (FocusState) -> Unit,
) {
    val actions = Channel<FocusAction>(Channel.CONFLATED)
    private var state = FocusState(device.serial)
        set(value) {
            field = value
            publish(value)
        }
    private var session: FocusUseCase.Session? = null

    suspend fun run() {
        try {
            state = state.copy(support = useCase.probe(device))
            var missed = 0
            while (currentCoroutineContext().isActive) {
                val action = if (session == null) actions.receive() else withTimeoutOrNull(450) { actions.receive() }
                if (action == null) {
                    val data =
                        try {
                            useCase.sample(device)
                        } catch (_: TimeoutCancellationException) {
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    if (data?.attached == true) {
                        missed = 0
                        updateLive(data)
                    } else if (++missed >= 3) {
                        stop(QaLabel.FocusError)
                    }
                    continue
                }
                missed = 0
                state = state.copy(busy = true, message = null, file = null)
                try {
                    execute(action)
                } catch (_: TimeoutCancellationException) {
                    failed(action)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed(action)
                } finally {
                    state = state.copy(busy = false)
                }
            }
        } catch (_: TimeoutCancellationException) {
            state = FocusState(device.serial)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state = FocusState(device.serial)
        } finally {
            actions.close()
            withContext(NonCancellable) { stop() }
        }
    }

    private fun updateLive(data: FocusData) {
        val changed = !data.hasRoot || data.focus?.pkg != state.live?.focus?.pkg
        val reset = changed && state.panel in listOf(FocusPanel.Tree, FocusPanel.Scan)
        state =
            state.copy(
                live = data,
                tree = if (changed) null else state.tree,
                findings = if (changed) emptyList() else state.findings,
                panel = if (reset) FocusPanel.Live else state.panel,
            )
    }

    private suspend fun failed(action: FocusAction) {
        if (action == FocusAction.Start) {
            stop(QaLabel.FocusError)
            state = state.copy(support = null)
        } else {
            state = state.copy(message = QaLabel.Stale)
        }
    }

    private suspend fun stop(message: QaLabel? = null) {
        val running = session
        if (running != null) {
            try {
                lock.withLock { useCase.stop(running) }
                session = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = state.copy(message = QaLabel.SessionError)
                return
            }
        }
        state = FocusState(device.serial, state.support, message = message)
    }

    private suspend fun execute(action: FocusAction) {
        when (action) {
            FocusAction.Retry -> state = state.copy(support = useCase.probe(device))
            FocusAction.Start -> {
                check(session == null)
                val support = checkNotNull(state.support)
                lock.withLock { session = useCase.start(device, support) }
                val data = checkNotNull(useCase.sample(device))
                val available =
                    try {
                        withTimeoutOrNull(8_000) { capture.evidenceAvailable(device) } == true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                state = state.copy(live = data, capture = available)
            }
            FocusAction.Stop -> stop()
            FocusAction.Clear -> updateLive(checkNotNull(useCase.sample(device, clear = true)))
            is FocusAction.Show -> {
                check(session != null)
                if (action.panel == FocusPanel.Tree || action.panel == FocusPanel.Scan) {
                    val data = checkNotNull(useCase.sample(device, tree = true))
                    check(data.nodes.isNotEmpty())
                    state = state.copy(tree = data, findings = FocusScanner.scan(data), panel = action.panel)
                } else {
                    state = state.copy(panel = action.panel)
                }
            }
            is FocusAction.Mark -> {
                val item = checkNotNull(state.tree).nodes[action.index]
                check(item.signature == action.signature && item.onScreen(checkNotNull(state.tree)))
                val result = checkNotNull(useCase.sample(device, mark = action.index to item))
                check(result.marked)
                state = state.copy(live = result.copy(nodes = emptyList()))
            }
            FocusAction.Save -> {
                check(state.capture)
                val snapshot = checkNotNull(useCase.sample(device, tree = true))
                check(snapshot.active && !snapshot.preview && snapshot.nodes.isNotEmpty())
                val file =
                    capture.evidence(device, snapshot) {
                        val fresh = useCase.sample(device)
                        fresh?.active == true && !fresh.preview && fresh.focus == snapshot.focus
                    }
                state = state.copy(file = file)
            }
        }
    }
}
