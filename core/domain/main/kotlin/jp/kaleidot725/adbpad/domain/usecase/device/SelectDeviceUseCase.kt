package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.repository.DeviceRepository

class SelectDeviceUseCase(
    private val deviceRepository: DeviceRepository,
) {
    suspend operator fun invoke(device: Device): Boolean = deviceRepository.selectDevice(device)

    suspend fun remap(
        previous: String,
        replacement: String?,
    ): Boolean = deviceRepository.remapSelection(previous, replacement)
}
