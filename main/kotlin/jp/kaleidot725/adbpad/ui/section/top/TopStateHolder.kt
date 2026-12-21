package jp.kaleidot725.adbpad.ui.section.top

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceLiveness
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierLevel
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierPreset
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.repository.DeviceSettingsRepository
import jp.kaleidot725.adbpad.domain.usecase.command.ExecuteDeviceControlCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.FocusUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.GetRemoteControlsUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.QaToolsUseCase
import jp.kaleidot725.adbpad.domain.usecase.command.RemoteSettingsUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.CheckDeviceLivenessUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.ConnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.DisconnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetLastWirelessAdbTargetUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSelectedDeviceFlowUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetWifiAddressUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.PairDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.RestartDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SaveSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SelectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.UpdateDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.GetScrcpyTierPresetsUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.LaunchScrcpyUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.ProfileDeviceUseCase
import jp.kaleidot725.adbpad.ui.container.AppBroadCast
import jp.kaleidot725.adbpad.ui.container.AppUnicast
import jp.kaleidot725.adbpad.ui.section.top.state.FocusState
import jp.kaleidot725.adbpad.ui.section.top.state.QaState
import jp.kaleidot725.adbpad.ui.section.top.state.SavedWirelessDevice
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopSideEffect
import jp.kaleidot725.adbpad.ui.section.top.state.TopState
import jp.kaleidot725.pulse.mvi.PulseStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class TopStateHolder(
    private val updateDevicesUseCase: UpdateDevicesUseCase,
    private val getSelectedDeviceFlowUseCase: GetSelectedDeviceFlowUseCase,
    private val selectDeviceUseCase: SelectDeviceUseCase,
    private val executeDeviceControlCommandUseCase: ExecuteDeviceControlCommandUseCase,
    private val getRemoteControlsUseCase: GetRemoteControlsUseCase,
    private val qaTools: QaToolsUseCase,
    private val focusUseCase: FocusUseCase,
    private val remoteSettingsUseCase: RemoteSettingsUseCase,
    private val launchScrcpyUseCase: LaunchScrcpyUseCase,
    private val connectDeviceUseCase: ConnectDeviceUseCase,
    private val pairDeviceUseCase: PairDeviceUseCase,
    private val disconnectDeviceUseCase: DisconnectDeviceUseCase,
    private val checkDeviceLivenessUseCase: CheckDeviceLivenessUseCase,
    private val restartDeviceUseCase: RestartDeviceUseCase,
    private val getScrcpyTierPresetsUseCase: GetScrcpyTierPresetsUseCase,
    private val profileDeviceUseCase: ProfileDeviceUseCase,
    private val deviceSettingsRepository: DeviceSettingsRepository,
    private val getLastWirelessAdbTargetUseCase: GetLastWirelessAdbTargetUseCase,
    private val getWifiAddressUseCase: GetWifiAddressUseCase,
    private val getSavedWirelessDevicesUseCase: GetSavedWirelessDevicesUseCase,
    private val saveSavedWirelessDevicesUseCase: SaveSavedWirelessDevicesUseCase,
) : PulseStore<TopState, TopAction, TopSideEffect, AppBroadCast, AppUnicast>(TopState()) {
    private var deviceJob: Job? = null
    private var selectedDeviceJob: Job? = null
    private var autoConnectJob: Job? = null

    private var wirelessJob: Job? = null
    private var profileJob: Job? = null
    private val settingsLock = Mutex()

    private data class RemotePress(
        val device: Device,
        val command: DeviceControlCommand?,
        val time: Long,
    )

    private val remoteKeys = Channel<RemotePress>(capacity = 16)

    @Volatile private var qaSession: QaSession? = null

    @Volatile private var tracker: FocusTracker? = null
    private var remoteJob: Job? = null
    private var controlsJob: Job? = null
    private val deviceLists = state.filter { it.hasDeviceList }.map { it.devices }

    override fun onSetup() {
        collectDevices()
        collectRemoteKeys()
        coroutineScope.launch {
            refreshSavedDevices()
            startAutoConnect()
        }
        coroutineScope.launch {
            val presets = getScrcpyTierPresetsUseCase()
            update { copy(scrcpyTierPresets = presets) }
        }
    }

    override fun onAction(uiAction: TopAction) {
        if (uiAction is TopAction.ExecuteCommand) {
            val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
            if (uiAction.serial != null && uiAction.serial != device.serial) return
            if (currentState.qa.busy is QaOperation.Replay) return
            if (remoteKeys
                    .trySend(
                        RemotePress(device, uiAction.command, System.nanoTime()),
                    ).isFailure
            ) {
                update { copy(remoteCommandFailed = true) }
            }
            return
        }
        coroutineScope.launch {
            when (uiAction) {
                is TopAction.Focus -> {
                    val current = tracker ?: return@launch
                    if (current.device.serial == uiAction.serial &&
                        currentState.showRemote &&
                        getSelectedDeviceFlowUseCase.commandSerial() == uiAction.serial
                    ) {
                        current.actions.trySend(uiAction.action)
                    }
                }
                is TopAction.RunQa -> {
                    val session = qaSession ?: return@launch
                    if (session.device.serial != uiAction.serial ||
                        !currentState.showRemote ||
                        getSelectedDeviceFlowUseCase.commandSerial() != uiAction.serial
                    ) {
                        return@launch
                    }
                    if (uiAction.operation == QaOperation.StopSequence) {
                        remoteKeys.send(RemotePress(session.device, null, System.nanoTime()))
                    } else {
                        session.perform(uiAction.operation)
                    }
                }
                is TopAction.OpenSettingsPage -> remoteSettings(uiAction.serial, uiAction)
                is TopAction.SetAccessibility -> remoteSettings(uiAction.serial, uiAction)
                is TopAction.RefreshRemoteSettings -> remoteSettings(uiAction.serial)
                TopAction.OpenRemote -> update { copy(showRemote = true, remoteCommandFailed = false) }
                TopAction.CloseRemote -> update { copy(showRemote = false) }
                is TopAction.SelectDevice -> {
                    wirelessJob?.cancel()
                    selectDeviceUseCase(uiAction.device)
                }
                TopAction.LaunchScrcpy -> launchScrcpy()
                TopAction.OpenScrcpyTierDialog -> update { copy(showScrcpyTierDialog = true) }
                TopAction.CloseScrcpyTierDialog -> update { copy(showScrcpyTierDialog = false) }
                TopAction.DismissScrcpyError -> update { copy(scrcpyError = null) }
                is TopAction.LaunchScrcpyWithTier -> launchScrcpyWithTier(uiAction.level)
                TopAction.ScanDeviceProfile -> scanDeviceProfile()
                TopAction.LaunchScrcpyWithProfile -> launchScrcpyWithProfile()
                TopAction.CheckDeviceLiveness -> checkDeviceLiveness()
                TopAction.RestartDevice -> restartDevice()
                TopAction.Refresh -> unicast(AppUnicast.Refresh)
                TopAction.OpenWirelessAdb -> openWirelessAdb()
                is TopAction.EditSavedDevice -> openWirelessAdb(uiAction.target)
                is TopAction.ConnectSavedDevice -> {
                    openWirelessAdb(uiAction.target)
                    runWireless { connectWirelessAdb(uiAction.target) }
                }
                is TopAction.SaveWirelessDevice ->
                    runWireless {
                        storeSavedDevice(uiAction.target, uiAction.name.trim(), uiAction.reconnect)
                        closeWirelessAdb()
                    }
                TopAction.RemoveSavedDevice -> runWireless { removeSavedDevice() }
                TopAction.CloseWirelessAdb -> {
                    wirelessJob?.cancel()
                    closeWirelessAdb()
                }
                is TopAction.ReadUsbAddress -> runWireless { readUsbAddress(uiAction.device) }
                is TopAction.ConnectWirelessAdb ->
                    runWireless { connectWirelessAdb(uiAction.target, uiAction.name.trim(), uiAction.reconnect) }
                is TopAction.PairWirelessAdb -> runWireless { pairWirelessAdb(uiAction.target, uiAction.code) }
                is TopAction.DisconnectWirelessAdb -> runWireless { disconnectWirelessAdb(uiAction.target) }
            }
        }
    }

    override fun onReceive(broadcast: AppBroadCast) {
        when (broadcast) {
            AppBroadCast.Refresh -> {
                collectDevices()
                coroutineScope.launch { refreshSavedDevices() }
            }
        }
    }

    suspend fun shutdownRemote() {
        withTimeoutOrNull(15_000) { controlsJob?.cancelAndJoin() }
    }

    private fun collectRemoteKeys() {
        remoteJob?.cancel()
        remoteJob =
            coroutineScope.launch {
                for ((device, command, time) in remoteKeys) {
                    if (currentState.selectedDevice != device || !device.isReady) continue
                    if (getSelectedDeviceFlowUseCase.commandSerial() != device.serial) continue
                    if (command == null) {
                        qaSession?.takeIf { it.device == device }?.perform(QaOperation.StopSequence)
                        continue
                    }
                    val sent = withTimeoutOrNull(3_000L) { executeDeviceControlCommandUseCase(device, command) } == true
                    if (sent) qaSession?.takeIf { it.device == device }?.keySent(command, time)
                    update { if (selectedDevice == device) copy(remoteCommandFailed = !sent) else this }
                }
            }
        controlsJob?.cancel()
        controlsJob =
            coroutineScope.launch {
                state
                    .map { it.selectedDevice?.takeIf { device -> it.showRemote && device.isReady } }
                    .distinctUntilChanged()
                    .collectLatest { device ->
                        qaSession?.close()
                        qaSession = null
                        tracker = null
                        update {
                            copy(
                                qa = QaState(),
                                focus = FocusState(),
                                playbackKeys = emptySet(),
                                remoteHasVolume = false,
                                remoteCommandFailed = false,
                                remoteSettings = null,
                                settingsFailed = false,
                                settingsBusy = false,
                            )
                        }
                        if (device == null) return@collectLatest
                        val session = QaSession(device, qaTools, { currentState.devices }, settingsLock) { remoteSettings(device.serial) }
                        qaSession = session
                        val focus =
                            FocusTracker(device, focusUseCase, qaTools.capture, settingsLock) { value ->
                                update { if (selectedDevice == device && showRemote) copy(focus = value) else this }
                            }
                        tracker = focus
                        coroutineScope {
                            launch { focus.run() }
                            launch {
                                session.state.collect { value ->
                                    update { if (selectedDevice == device && showRemote) copy(qa = value) else this }
                                }
                            }
                            launch { remoteSettings(device.serial) }
                            val volume = getRemoteControlsUseCase.hasVolume(device)
                            update { copy(remoteHasVolume = volume) }
                            while (isActive) {
                                val keys = getRemoteControlsUseCase.playback(device)
                                update { copy(playbackKeys = keys) }
                                delay(3_000L)
                            }
                        }
                    }
            }
    }

    private suspend fun remoteSettings(
        serial: String,
        action: TopAction? = null,
    ) {
        settingsLock.withLock {
            val device = currentState.selectedDevice?.takeIf { it.isReady && it.serial == serial } ?: return
            if (!currentState.showRemote || getSelectedDeviceFlowUseCase.commandSerial() != serial) return
            val previous = currentState.remoteSettings?.takeIf { it.serial == serial }
            update { copy(settingsBusy = true, settingsFailed = false) }
            try {
                val success =
                    withTimeoutOrNull(12_000L) {
                        val applied =
                            when (action) {
                                is TopAction.SetAccessibility ->
                                    previous != null && remoteSettingsUseCase.change(device, previous, action.toggle, action.enabled)
                                is TopAction.OpenSettingsPage ->
                                    previous != null && remoteSettingsUseCase.open(device, action.page, previous)
                                else -> true
                            }
                        if (action !is TopAction.OpenSettingsPage) {
                            val loaded = remoteSettingsUseCase.load(device)
                            update { if (selectedDevice == device && showRemote) copy(remoteSettings = loaded) else this }
                        }
                        applied
                    }
                update { if (selectedDevice == device) copy(settingsBusy = false, settingsFailed = success != true) else this }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                update { if (selectedDevice == device) copy(settingsBusy = false, settingsFailed = true) else this }
            }
        }
    }

    private suspend fun launchScrcpy() {
        val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
        launchScrcpyReportingErrors(device, null)
    }

    private suspend fun launchScrcpyReportingErrors(
        device: Device,
        preset: ScrcpyTierPreset?,
    ) {
        val error =
            try {
                launchScrcpyUseCase(device, preset)
            } catch (e: Exception) {
                e.message ?: e.toString()
            }
        if (error != null) {
            println("Failed to launch Scrcpy for ${device.serial}: $error")
            update { copy(scrcpyError = error) }
        }
    }

    private suspend fun launchScrcpyWithTier(level: ScrcpyTierLevel) {
        val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
        update { copy(showScrcpyTierDialog = false) }
        launchScrcpyReportingErrors(device, currentState.scrcpyTierPresets.get(level))
    }

    private suspend fun scanDeviceProfile() {
        val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
        update { copy(isProfilingDevice = true, profilingStatus = "Starting scan...") }
        try {
            val profile = profileDeviceUseCase(device) { status -> update { copy(profilingStatus = status) } }
            update { copy(deviceProfile = profile, isProfilingDevice = false) }
        } catch (e: Exception) {
            println("Failed to profile device ${device.serial}: ${e.message}")
            update { copy(isProfilingDevice = false, profilingStatus = "Scan failed: ${e.message}") }
        }
    }

    private suspend fun launchScrcpyWithProfile() {
        val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
        val profile = currentState.deviceProfile ?: return
        update { copy(showScrcpyTierDialog = false) }
        launchScrcpyReportingErrors(device, profile.toTierPreset())
    }

    private suspend fun openWirelessAdb(target: WirelessAdbTarget? = null) {
        wirelessJob?.cancel()
        val saved = currentState.savedDevices.find { it.target == target }
        update {
            copy(
                showWirelessAdbDialog = true,
                wirelessAdbStatus = "",
                wirelessAdbLoading = false,
                wirelessAdbFailed = false,
                paired = false,
                usbAddress = null,
                dialogTarget = target ?: WirelessAdbTarget(),
                dialogName = saved?.name.orEmpty(),
                editingSavedDevice = target,
            )
        }
    }

    private suspend fun closeWirelessAdb() {
        update { copy(showWirelessAdbDialog = false, wirelessAdbLoading = false, editingSavedDevice = null) }
    }

    private fun runWireless(operation: suspend () -> Unit) {
        if (wirelessJob?.isActive == true) return
        wirelessJob =
            coroutineScope.launch {
                update { copy(wirelessAdbLoading = true, wirelessAdbStatus = "", wirelessAdbFailed = false, paired = false) }
                try {
                    operation()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    update { copy(wirelessAdbFailed = true, wirelessAdbStatus = e.message ?: Language.wirelessAdbConnectHint) }
                }
                update { copy(wirelessAdbLoading = false) }
            }
    }

    private suspend fun refreshSavedDevices() {
        val saved = getSavedWirelessDevicesUseCase().map { SavedWirelessDevice(it, loadCustomName(it.serial)) }
        val reconnect = getLastWirelessAdbTargetUseCase()
        update { copy(savedDevices = saved, reconnectTarget = reconnect) }
    }

    private suspend fun saveTargets(
        targets: List<WirelessAdbTarget>,
        reconnect: WirelessAdbTarget,
    ) {
        check(saveSavedWirelessDevicesUseCase(targets, reconnect)) { Language.saveDeviceFailed }
        refreshSavedDevices()
    }

    private suspend fun storeSavedDevice(
        target: WirelessAdbTarget,
        name: String,
        reconnect: Boolean,
    ) {
        require(target.isValid) { Language.invalidEndpoint }
        val previous = currentState.editingSavedDevice
        val saved = getSavedWirelessDevicesUseCase()
        val moved = previous != null && previous != target
        check(!moved || target !in saved) { Language.duplicateAddress }
        val device = Device(target.serial, "", DeviceState.OFFLINE)
        val original = if (moved) device.copy(serial = previous.serial) else device
        val settings = deviceSettingsRepository.getDeviceSettings(original)
        val customName = name.ifBlank { if (previous == null) settings.customName else null }
        val updated = settings.copy(deviceId = target.serial, customName = customName)
        if (updated != settings) {
            check(deviceSettingsRepository.saveDeviceSettings(device, updated)) { Language.saveDeviceFailed }
        }

        val auto = currentState.reconnectTarget
        val nextAuto =
            when {
                reconnect -> target
                auto == target || auto == previous -> WirelessAdbTarget()
                else -> auto
            }
        val targets = if (moved) saved.map { if (it == previous) target else it } else saved + target
        saveTargets(targets.distinct(), nextAuto)
        if (moved) {
            check(selectDeviceUseCase.remap(previous.serial, target.serial)) { Language.saveDeviceFailed }
            deviceSettingsRepository.deleteDeviceSettings(original)
            try {
                withTimeoutOrNull(3_000L) { disconnectDeviceUseCase(previous.host, previous.port) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun removeSavedDevice() {
        val target = currentState.editingSavedDevice ?: return
        val auto = currentState.reconnectTarget
        saveTargets(getSavedWirelessDevicesUseCase() - target, if (auto == target) WirelessAdbTarget() else auto)
        check(selectDeviceUseCase.remap(target.serial, null)) { Language.saveDeviceFailed }
        closeWirelessAdb()
    }

    private suspend fun connectWirelessAdb(
        target: WirelessAdbTarget,
        name: String? = null,
        reconnect: Boolean = false,
    ) {
        val previous = currentState.editingSavedDevice
        if (name != null && previous != null && previous != target) {
            check(currentState.savedDevices.none { it.target == target }) { Language.duplicateAddress }
        }
        update { copy(wirelessAdbStatus = Language.deviceHintConnecting) }
        val device =
            connectDeviceUseCase(target, deviceLists) {
                update { copy(wirelessAdbStatus = Language.deviceHintUnauthorized) }
            } ?: error(Language.connectionTimeout)
        if (name != null) storeSavedDevice(target, name, reconnect)
        val ready = currentState.devices.firstOrNull { it.serial == device.serial && it.isReady } ?: error(Language.connectionTimeout)
        check(selectDeviceUseCase(ready)) { Language.saveDeviceFailed }
        closeWirelessAdb()
    }

    private suspend fun readUsbAddress(device: Device) {
        update { copy(usbAddress = null) }
        val address = getWifiAddressUseCase(device) ?: error(Language.usbAddressMissing)
        check(currentState.selectedDevice == device) { Language.usbAddressMissing }
        update { copy(usbAddress = address) }
    }

    private suspend fun pairWirelessAdb(
        target: WirelessAdbTarget,
        code: String,
    ) {
        require(target.isValid) { Language.invalidEndpoint }
        val result =
            try {
                withTimeoutOrNull(20_000L) { pairDeviceUseCase(target.host, target.port, code) }
                    ?: error(Language.connectionTimeout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error(e.message?.replace(code, "******") ?: Language.pairAdbHint)
            }
        check(result.trim().startsWith("successfully paired", true)) {
            result.replace(code, "******").ifBlank { Language.pairAdbHint }
        }
        update { copy(paired = true, wirelessAdbStatus = Language.pairedHint) }
    }

    private suspend fun disconnectWirelessAdb(target: WirelessAdbTarget) {
        require(target.isValid) { Language.invalidEndpoint }
        if (currentState.reconnectTarget == target) {
            saveTargets(getSavedWirelessDevicesUseCase(), WirelessAdbTarget())
        }
        val result =
            withTimeoutOrNull(8_000L) { disconnectDeviceUseCase(target.host, target.port) }
                ?: error(Language.connectionTimeout)
        update { copy(wirelessAdbStatus = result, wirelessAdbFailed = !result.startsWith("disconnected", true)) }
    }

    private fun startAutoConnect() {
        autoConnectJob?.cancel()
        autoConnectJob =
            coroutineScope.launch {
                state
                    .map { if (it.showWirelessAdbDialog) null else it.reconnectTarget }
                    .distinctUntilChanged()
                    .collectLatest { target ->
                        if (target == null || !target.isValid) return@collectLatest
                        while (isActive) {
                            try {
                                connectDeviceUseCase(target, deviceLists, automatic = true)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                println("Auto-connect to ${target.serial} failed: ${e.message}")
                            }
                            delay(AUTO_CONNECT_INTERVAL)
                        }
                    }
            }
    }

    private suspend fun loadCustomName(serial: String): String =
        deviceSettingsRepository.getDeviceSettings(Device(serial, "", DeviceState.OFFLINE)).customName ?: ""

    private fun collectDevices() {
        deviceJob?.cancel()
        deviceJob =
            coroutineScope.launch {
                while (isActive) {
                    try {
                        val devices = updateDevicesUseCase()
                        update { copy(devices = devices, hasDeviceList = true) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        println("Device list refresh failed: ${e.message}")
                    }
                    delay(1000)
                }
            }

        selectedDeviceJob?.cancel()
        selectedDeviceJob =
            coroutineScope.launch {
                getSelectedDeviceFlowUseCase.includingUnavailable().collect { device ->
                    profileJob?.cancel()
                    update {
                        copy(
                            selectedDevice = device,
                            deviceLiveness = DeviceLiveness.UNKNOWN,
                            deviceProfile = null,
                            profilingStatus = "",
                        )
                    }
                    if (device?.isReady == true) {
                        profileJob =
                            coroutineScope.launch {
                                val profile = deviceSettingsRepository.getDeviceSettings(device).scrcpyProfile
                                update { if (selectedDevice == device) copy(deviceProfile = profile) else this }
                                checkDeviceLiveness(device)
                            }
                    }
                }
            }
    }

    private suspend fun checkDeviceLiveness(device: Device? = currentState.selectedDevice) {
        if (device?.isReady != true) return
        update { if (selectedDevice == device) copy(deviceLiveness = DeviceLiveness.CHECKING) else this }
        val liveness = checkDeviceLivenessUseCase(device)
        update { if (selectedDevice == device) copy(deviceLiveness = liveness) else this }
    }

    private suspend fun restartDevice() {
        val device = currentState.selectedDevice?.takeIf { it.isReady } ?: return
        restartDeviceUseCase(device)
        update { if (selectedDevice == device) copy(deviceLiveness = DeviceLiveness.CHECKING) else this }
        delay(RESTART_RECHECK_DELAY)
        if (currentState.selectedDevice == device) {
            checkDeviceLiveness(device)
        }
    }

    companion object {
        private const val RESTART_RECHECK_DELAY = 15_000L
        private const val AUTO_CONNECT_INTERVAL = 10_000L
    }
}
