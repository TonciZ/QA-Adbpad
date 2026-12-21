package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import kotlinx.coroutines.withTimeoutOrNull

class GetWifiAddressUseCase(
    private val commands: NormalCommandRepository,
) {
    suspend operator fun invoke(device: Device): String? {
        if (!device.isReady || !device.isUsb) return null
        return withTimeoutOrNull(5_000L) {
            wifiAddress(commands.queryShell(device, "ip -o -4 addr show"))
                ?: wifiAddress(commands.queryShell(device, "ip -4 route"))
        }
    }

    companion object {
        private val address = Regex("""(?:^|\s)(?:wlan|wifi)\d+(?:@\S+)?\s+.*?\b(?:inet|src)\s+([0-9.]+)""")

        internal fun wifiAddress(output: String): String? =
            output
                .lineSequence()
                .mapNotNull { address.find(it)?.groupValues?.get(1) }
                .firstOrNull { WirelessAdbTarget(it).isValid && !it.startsWith("127.") && it != "0.0.0.0" }
    }
}
