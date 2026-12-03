package jp.kaleidot725.adbpad.ui.section.top

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceLiveness
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierLevel
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierPreset
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.repository.DeviceSettingsRepository
import jp.kaleidot725.adbpad.domain.usecase.command.ExecuteDeviceControlCommandUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.CheckDeviceLivenessUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.ConnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.DisconnectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetLastWirelessAdbTargetUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.GetSelectedDeviceFlowUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.PairDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.RestartDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SaveLastWirelessAdbTargetUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SaveSavedWirelessDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.SelectDeviceUseCase
import jp.kaleidot725.adbpad.domain.usecase.device.UpdateDevicesUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.GetScrcpyTierPresetsUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.LaunchScrcpyUseCase
import jp.kaleidot725.adbpad.domain.usecase.scrcpy.ProfileDeviceUseCase
import jp.kaleidot725.adbpad.ui.container.AppBroadCast
import jp.kaleidot725.adbpad.ui.container.AppUnicast
import jp.kaleidot725.adbpad.ui.section.top.state.SavedWirelessDevice
import jp.kaleidot725.adbpad.ui.section.top.state.TopAction
import jp.kaleidot725.adbpad.ui.section.top.state.TopSideEffect
import jp.kaleidot725.adbpad.ui.section.top.state.TopState
import jp.kaleidot725.pulse.mvi.PulseStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TopStateHolder(
    private val updateDevicesUseCase: UpdateDevicesUseCase,
    private val getSelectedDeviceFlowUseCase: GetSelectedDeviceFlowUseCase,
    private val selectDeviceUseCase: SelectDeviceUseCase,
    private val executeDeviceControlCommandUseCase: ExecuteDeviceControlCommandUseCase,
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
    private val saveLastWirelessAdbTargetUseCase: SaveLastWirelessAdbTargetUseCase,
    private val getSavedWirelessDevicesUseCase: GetSavedWirelessDevicesUseCase,
    private val saveSavedWirelessDevicesUseCase: SaveSavedWirelessDevicesUseCase,
) : PulseStore<TopState, TopAction, TopSideEffect, AppBroadCast, AppUnicast>(TopState()) {
    private var deviceJob: Job? = null
    private var selectedDeviceJob: Job? = null
    private var autoConnectJob: Job? = null

    private var autoConnectEnabled = true

    override fun onSetup() {
        collectDevices()
        startAutoConnect()
        coroutineScope.launch { refreshSavedDevices() }
        coroutineScope.launch {
            val presets = getScrcpyTierPresetsUseCase()
            update { copy(scrcpyTierPresets = presets) }
        }
    }

    override fun onAction(uiAction: TopAction) {
        coroutineScope.launch {
            when (uiAction) {
                is TopAction.ExecuteCommand -> executeCommand(uiAction.command)
                is TopAction.SelectDevice -> selectDevice(uiAction.device)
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
                is TopAction.ConnectSavedDevice -> connectSavedDevice(uiAction.target)
                is TopAction.EditSavedDevice -> editSavedDevice(uiAction.target)
                is TopAction.SaveWirelessDevice -> saveWirelessDevice(uiAction.host, uiAction.port, uiAction.name)
                TopAction.RemoveSavedDevice -> removeSavedDevice()
                TopAction.CloseWirelessAdb ->
                    update {
                        copy(
                            showWirelessAdbDialog = false,
                            wirelessAdbStatus = "",
                            wirelessAdbLoading = false,
                            editingSavedDevice = null,
                        )
                    }
                is TopAction.ConnectWirelessAdb -> connectWirelessAdb(uiAction.host, uiAction.port, uiAction.name)
                is TopAction.PairWirelessAdb -> pairWirelessAdb(uiAction.host, uiAction.port, uiAction.code)
                is TopAction.DisconnectWirelessAdb -> disconnectWirelessAdb(uiAction.host, uiAction.port)
            }
        }
    }

    override fun onReceive(broadcast: AppBroadCast) {
        when (broadcast) {
            AppBroadCast.Refresh -> collectDevices()
        }
    }

    private suspend fun selectDevice(device: Device) {
        selectDeviceUseCase(device)
    }

    private suspend fun executeCommand(command: DeviceControlCommand) {
        val device = currentState.selectedDevice ?: return
        executeDeviceControlCommandUseCase(
            device = device,
            command = command,
        )
    }

    private suspend fun launchScrcpy() {
        val device = currentState.selectedDevice ?: return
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
        val device = currentState.selectedDevice ?: return
        update { copy(showScrcpyTierDialog = false) }
        launchScrcpyReportingErrors(device, currentState.scrcpyTierPresets.get(level))
    }

    private suspend fun scanDeviceProfile() {
        val device = currentState.selectedDevice ?: return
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
        val device = currentState.selectedDevice ?: return
        val profile = currentState.deviceProfile ?: return
        update { copy(showScrcpyTierDialog = false) }
        launchScrcpyReportingErrors(device, profile.toTierPreset())
    }

    private suspend fun openWirelessAdb() {
        val target = getLastWirelessAdbTargetUseCase()
        val name = if (target.host.isBlank()) "" else loadCustomName(target.serial)
        update {
            copy(
                showWirelessAdbDialog = true,
                wirelessAdbStatus = "",
                lastWirelessAdbTarget = target,
                lastWirelessAdbName = name,
                editingSavedDevice = null,
            )
        }
    }

    private suspend fun refreshSavedDevices() {
        val saved = getSavedWirelessDevicesUseCase().map { SavedWirelessDevice(it, loadCustomName(it.serial)) }
        update { copy(savedDevices = saved) }
    }

    private suspend fun connectSavedDevice(target: WirelessAdbTarget) {
        saveLastWirelessAdbTargetUseCase(target)
        autoConnectEnabled = true
        try {
            connectDeviceUseCase(target.host, target.port)
        } catch (e: Exception) {
            println("Connect to ${target.serial} failed: ${e.message}")
        }
    }

    private suspend fun editSavedDevice(target: WirelessAdbTarget) {
        val name = loadCustomName(target.serial)
        update {
            copy(
                showWirelessAdbDialog = true,
                wirelessAdbStatus = "",
                lastWirelessAdbTarget = target,
                lastWirelessAdbName = name,
                editingSavedDevice = target,
            )
        }
    }

    private suspend fun saveWirelessDevice(
        hostText: String,
        port: Int,
        name: String,
    ) {
        storeSavedDevice(WirelessAdbTarget.parse(hostText, port), name.trim())
        update { copy(showWirelessAdbDialog = false, wirelessAdbStatus = "", editingSavedDevice = null) }
    }

    private suspend fun storeSavedDevice(
        target: WirelessAdbTarget,
        name: String,
    ) {
        val previous = currentState.editingSavedDevice
        val saved = getSavedWirelessDevicesUseCase()
        val moved = previous != null && previous != target

        if (moved) {
            val oldDevice = Device(previous.serial, "", DeviceState.OFFLINE)
            val oldSettings = deviceSettingsRepository.getDeviceSettings(oldDevice)
            deviceSettingsRepository.saveDeviceSettings(
                Device(target.serial, "", DeviceState.OFFLINE),
                oldSettings.copy(deviceId = target.serial),
            )
            deviceSettingsRepository.deleteDeviceSettings(oldDevice)
            if (getLastWirelessAdbTargetUseCase() == previous) saveLastWirelessAdbTargetUseCase(target)
            try {
                disconnectDeviceUseCase(previous.host, previous.port)
            } catch (_: Exception) {
            }
        }
        saveCustomName(target.serial, name)

        val updated =
            if (moved) saved.map { if (it == previous) target else it }.distinct() else (saved + target).distinct()
        saveSavedWirelessDevicesUseCase(updated)
        refreshSavedDevices()
    }

    private suspend fun removeSavedDevice() {
        val target = currentState.editingSavedDevice ?: return
        saveSavedWirelessDevicesUseCase(getSavedWirelessDevicesUseCase() - target)
        if (getLastWirelessAdbTargetUseCase() == target) saveLastWirelessAdbTargetUseCase(WirelessAdbTarget())
        refreshSavedDevices()
        update { copy(showWirelessAdbDialog = false, wirelessAdbStatus = "", editingSavedDevice = null) }
    }

    private suspend fun connectWirelessAdb(
        hostText: String,
        port: Int,
        name: String,
    ) {
        val (host, port) = WirelessAdbTarget.parse(hostText, port)
        update { copy(wirelessAdbLoading = true, wirelessAdbStatus = "") }
        try {
            val result = connectDeviceUseCase(host, port)
            if (isConnectSuccess(result)) {
                val target = WirelessAdbTarget(host, port)
                saveLastWirelessAdbTargetUseCase(target)
                storeSavedDevice(target, name.trim())
                autoConnectEnabled = true
                update { copy(lastWirelessAdbTarget = target, lastWirelessAdbName = name.trim(), editingSavedDevice = target) }
            }
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = result) }
        } catch (e: Exception) {
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = "Error: ${e.message}") }
        }
    }

    private suspend fun pairWirelessAdb(
        hostText: String,
        defaultPort: Int,
        code: String,
    ) {
        val target = WirelessAdbTarget.parse(hostText, defaultPort)
        update { copy(wirelessAdbLoading = true, wirelessAdbStatus = "") }
        try {
            val result = pairDeviceUseCase(target.host, target.port, code)
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = result) }
        } catch (e: Exception) {
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = "Error: ${e.message}") }
        }
    }

    private suspend fun disconnectWirelessAdb(
        hostText: String,
        defaultPort: Int,
    ) {
        val target = WirelessAdbTarget.parse(hostText, defaultPort)
        autoConnectEnabled = false
        update { copy(wirelessAdbLoading = true, wirelessAdbStatus = "") }
        try {
            val result = disconnectDeviceUseCase(target.host, target.port)
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = result) }
        } catch (e: Exception) {
            update { copy(wirelessAdbLoading = false, wirelessAdbStatus = "Error: ${e.message}") }
        }
    }

    private fun startAutoConnect() {
        autoConnectJob?.cancel()
        autoConnectJob =
            coroutineScope.launch {
                while (isActive) {
                    val target = getLastWirelessAdbTargetUseCase()
                    val serial = target.serial
                    val listed = currentState.devices.firstOrNull { it.serial == serial }
                    if (autoConnectEnabled && target.host.isNotBlank() && listed?.state != DeviceState.DEVICE) {
                        try {
                            if (listed?.state == DeviceState.OFFLINE) disconnectDeviceUseCase(target.host, target.port)
                            connectDeviceUseCase(target.host, target.port)
                        } catch (e: Exception) {
                            println("Auto-connect to $serial failed: ${e.message}")
                        }
                    }
                    delay(AUTO_CONNECT_INTERVAL)
                }
            }
    }

    private suspend fun loadCustomName(serial: String): String =
        deviceSettingsRepository.getDeviceSettings(Device(serial, "", DeviceState.OFFLINE)).customName ?: ""

    private suspend fun saveCustomName(
        serial: String,
        name: String,
    ) {
        val device = Device(serial, "", DeviceState.OFFLINE)
        val settings = deviceSettingsRepository.getDeviceSettings(device)
        val customName = name.ifBlank { null }
        if (settings.customName != customName) {
            deviceSettingsRepository.saveDeviceSettings(device, settings.copy(customName = customName))
        }
    }

    private fun isConnectSuccess(result: String): Boolean =
        result.contains("connected to") && !result.contains("failed") && !result.contains("cannot")

    private fun collectDevices() {
        deviceJob?.cancel()
        deviceJob =
            coroutineScope.launch {
                while (isActive) {
                    try {
                        val devices = updateDevicesUseCase()
                        update { this.copy(devices = devices) }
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
                getSelectedDeviceFlowUseCase().collect { device ->
                    update {
                        copy(
                            selectedDevice = device,
                            deviceLiveness = DeviceLiveness.UNKNOWN,
                            deviceProfile = null,
                            profilingStatus = "",
                        )
                    }
                    if (device != null) {
                        checkDeviceLiveness()
                        val profile = deviceSettingsRepository.getDeviceSettings(device).scrcpyProfile
                        if (currentState.selectedDevice == device) update { copy(deviceProfile = profile) }
                    }
                }
            }
    }

    private suspend fun checkDeviceLiveness() {
        val device = currentState.selectedDevice ?: return
        update { copy(deviceLiveness = DeviceLiveness.CHECKING) }
        val liveness = checkDeviceLivenessUseCase(device)
        if (currentState.selectedDevice == device) {
            update { copy(deviceLiveness = liveness) }
        }
    }

    private suspend fun restartDevice() {
        val device = currentState.selectedDevice ?: return
        restartDeviceUseCase(device)
        update { copy(deviceLiveness = DeviceLiveness.CHECKING) }
        delay(RESTART_RECHECK_DELAY)
        if (currentState.selectedDevice == device) {
            checkDeviceLiveness()
        }
    }

    companion object {
        private const val RESTART_RECHECK_DELAY = 15_000L
        private const val AUTO_CONNECT_INTERVAL = 10_000L
    }
}
