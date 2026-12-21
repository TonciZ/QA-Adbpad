package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.repository.DeviceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class GetSelectedDeviceFlowUseCase(
    private val deviceRepository: DeviceRepository,
) {
    suspend fun commandSerial(): String? = deviceRepository.commandSerial()

    fun includingUnavailable(): Flow<Device?> = deviceRepository.getSelectedDeviceFlow()

    operator fun invoke(): Flow<Device?> =
        includingUnavailable().map { device -> device?.takeIf { it.state == DeviceState.DEVICE } }.distinctUntilChanged()
}
