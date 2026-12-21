package jp.kaleidot725.adbpad.domain.model.device

import kotlinx.serialization.Serializable

@Serializable
data class Device(
    val serial: String,
    val name: String = "",
    val state: DeviceState,
) {
    val isReady: Boolean get() = state == DeviceState.DEVICE
    val isEmulator: Boolean get() = serial.startsWith("emulator-")
    val isNetwork: Boolean get() = ':' in serial || "._adb-tls-" in serial || "._adb." in serial
    val isUsb: Boolean get() = !isNetwork && !isEmulator

    val displayName: String = if (name.isNotBlank()) name else serial
}
