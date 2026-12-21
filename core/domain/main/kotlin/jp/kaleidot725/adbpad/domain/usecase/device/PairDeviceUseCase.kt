package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.repository.DeviceConnectionRepository

class PairDeviceUseCase(
    private val deviceConnectionRepository: DeviceConnectionRepository,
) {
    companion object {
        fun validCode(code: String): Boolean = code.length == 6 && code.all { it in '0'..'9' }
    }

    suspend operator fun invoke(
        host: String,
        port: Int,
        code: String,
    ): String {
        require(validCode(code))
        return deviceConnectionRepository.pairDevice(host, port, code)
    }
}
