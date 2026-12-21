package jp.kaleidot725.adbpad.ui.section.top.state

import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.command.SettingsPage
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.ScrcpyTierLevel
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.pulse.mvi.PulseAction

sealed class TopAction : PulseAction {
    data class SelectDevice(
        val device: Device,
    ) : TopAction()

    data class ExecuteCommand(
        val command: DeviceControlCommand,
        val serial: String? = null,
    ) : TopAction()

    data class OpenSettingsPage(
        val serial: String,
        val page: SettingsPage,
    ) : TopAction()

    data class SetAccessibility(
        val serial: String,
        val toggle: AccessibilityToggle,
        val enabled: Boolean,
    ) : TopAction()

    data class RefreshRemoteSettings(
        val serial: String,
    ) : TopAction()

    data class Focus(
        val serial: String,
        val action: FocusAction,
    ) : TopAction()

    data class RunQa(
        val serial: String,
        val operation: QaOperation,
    ) : TopAction()

    data object OpenRemote : TopAction()

    data object CloseRemote : TopAction()

    data object LaunchScrcpy : TopAction()

    data object OpenScrcpyTierDialog : TopAction()

    data object CloseScrcpyTierDialog : TopAction()

    data object DismissScrcpyError : TopAction()

    data class LaunchScrcpyWithTier(
        val level: ScrcpyTierLevel,
    ) : TopAction()

    data object ScanDeviceProfile : TopAction()

    data object LaunchScrcpyWithProfile : TopAction()

    data object CheckDeviceLiveness : TopAction()

    data object RestartDevice : TopAction()

    data object Refresh : TopAction()

    data object OpenWirelessAdb : TopAction()

    data object CloseWirelessAdb : TopAction()

    data class ConnectSavedDevice(
        val target: WirelessAdbTarget,
    ) : TopAction()

    data class EditSavedDevice(
        val target: WirelessAdbTarget,
    ) : TopAction()

    data class SaveWirelessDevice(
        val target: WirelessAdbTarget,
        val name: String,
        val reconnect: Boolean,
    ) : TopAction()

    data object RemoveSavedDevice : TopAction()

    data class ReadUsbAddress(
        val device: Device,
    ) : TopAction()

    data class ConnectWirelessAdb(
        val target: WirelessAdbTarget,
        val name: String,
        val reconnect: Boolean,
    ) : TopAction()

    data class PairWirelessAdb(
        val target: WirelessAdbTarget,
        val code: String,
    ) : TopAction()

    data class DisconnectWirelessAdb(
        val target: WirelessAdbTarget,
    ) : TopAction()
}
