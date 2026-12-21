package jp.kaleidot725.adbpad.ui.section.top.state

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.command.RemoteSettings
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceLiveness
import jp.kaleidot725.adbpad.domain.model.device.DeviceProfile
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierPresets
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.pulse.mvi.PulseState

data class TopState(
    val devices: List<Device> = emptyList(),
    val selectedDevice: Device? = null,
    val hasDeviceList: Boolean = false,
    val deviceLiveness: DeviceLiveness = DeviceLiveness.UNKNOWN,
    val focus: FocusState = FocusState(),
    val qa: QaState = QaState(),
    val showRemote: Boolean = false,
    val remoteSettings: RemoteSettings? = null,
    val settingsBusy: Boolean = false,
    val settingsFailed: Boolean = false,
    val remoteHasVolume: Boolean = false,
    val playbackKeys: Set<DeviceControlCommand> = emptySet(),
    val remoteCommandFailed: Boolean = false,
    val showWirelessAdbDialog: Boolean = false,
    val wirelessAdbStatus: String = "",
    val wirelessAdbLoading: Boolean = false,
    val wirelessAdbFailed: Boolean = false,
    val paired: Boolean = false,
    val usbAddress: String? = null,
    val reconnectTarget: WirelessAdbTarget = WirelessAdbTarget(),
    val dialogTarget: WirelessAdbTarget = WirelessAdbTarget(),
    val dialogName: String = "",
    val savedDevices: List<SavedWirelessDevice> = emptyList(),
    val editingSavedDevice: WirelessAdbTarget? = null,
    val showScrcpyTierDialog: Boolean = false,
    val scrcpyTierPresets: ScrcpyTierPresets = ScrcpyTierPresets(),
    val deviceProfile: DeviceProfile? = null,
    val isProfilingDevice: Boolean = false,
    val profilingStatus: String = "",
    val scrcpyError: String? = null,
) : PulseState

data class SavedWirelessDevice(
    val target: WirelessAdbTarget,
    val name: String,
)
