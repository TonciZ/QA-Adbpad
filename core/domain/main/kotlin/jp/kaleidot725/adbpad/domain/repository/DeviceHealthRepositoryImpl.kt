package jp.kaleidot725.adbpad.domain.repository

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceLiveness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class DeviceHealthRepositoryImpl(
    private val settingRepository: SettingRepository,
) : DeviceHealthRepository {
    override suspend fun checkLiveness(device: Device): DeviceLiveness =
        withContext(Dispatchers.IO) {
            var process: Process? = null
            try {
                withTimeout(LIVENESS_TIMEOUT) {
                    process = AdbBinary.processBuilder(settingRepository, "-s", device.serial, "shell", "echo", "ok").start()
                    val exitCode = process!!.waitFor()
                    if (exitCode == 0) DeviceLiveness.RESPONSIVE else DeviceLiveness.UNRESPONSIVE
                }
            } catch (e: TimeoutCancellationException) {
                process?.destroyForcibly()
                DeviceLiveness.UNRESPONSIVE
            } catch (e: Exception) {
                DeviceLiveness.UNRESPONSIVE
            }
        }

    override suspend fun restart(device: Device) {
        withContext(Dispatchers.IO) {
            try {
                AdbBinary.processBuilder(settingRepository, "-s", device.serial, "reboot").start()
            } catch (e: Exception) {
            }
        }
    }

    companion object {
        private const val LIVENESS_TIMEOUT = 5_000L
    }
}
