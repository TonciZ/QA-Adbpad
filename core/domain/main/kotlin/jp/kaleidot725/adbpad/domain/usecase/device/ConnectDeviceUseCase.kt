package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.model.language.Language
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.repository.DeviceConnectionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

class ConnectDeviceUseCase(
    private val deviceConnectionRepository: DeviceConnectionRepository,
) {
    suspend operator fun invoke(
        target: WirelessAdbTarget,
        devices: Flow<List<Device>>,
        automatic: Boolean = false,
        onAuthorizationRequired: suspend () -> Unit = {},
    ): Device? {
        require(target.isValid) { Language.invalidEndpoint }
        val matches = devices.map { list -> list.find { it.serial == target.serial } }
        return withTimeoutOrNull(if (automatic) 8_000L else 30_000L) {
            val listed = matches.first()
            if (listed?.isReady == true) return@withTimeoutOrNull listed
            if (listed == null || listed.state == DeviceState.OFFLINE) {
                if (listed != null) deviceConnectionRepository.disconnectDevice(target.host, target.port)
                val response = deviceConnectionRepository.connectDevice(target.host, target.port).trim()
                if (!response.startsWith("connected to ", true) && !response.startsWith("already connected to ", true)) {
                    if (response.contains("authenticate", true)) {
                        onAuthorizationRequired()
                    } else {
                        error(response.ifBlank { Language.wirelessAdbConnectHint })
                    }
                }
            } else if (automatic) {
                return@withTimeoutOrNull null
            }
            matches.first { device ->
                if (device?.state == DeviceState.UNAUTHORIZED || device?.state == DeviceState.AUTHORIZING) {
                    onAuthorizationRequired()
                }
                device?.isReady == true
            }
        }
    }
}
