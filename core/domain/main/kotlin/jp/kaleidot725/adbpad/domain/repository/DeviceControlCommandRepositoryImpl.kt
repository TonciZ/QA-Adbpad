package jp.kaleidot725.adbpad.domain.repository

import com.malinskiy.adam.request.shell.v1.ShellCommandRequest
import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.device.Device
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeviceControlCommandRepositoryImpl(
    private val adbClientProvider: AdbClientProvider,
) : DeviceControlCommandRepository {
    private suspend fun client() = adbClientProvider.client()

    override suspend fun sendCommand(
        device: Device,
        command: DeviceControlCommand,
        onStart: suspend () -> Unit,
        onComplete: suspend () -> Unit,
        onFailed: suspend () -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            try {
                onStart()

                val request = ShellCommandRequest("input keyevent ${command.keyCode}")
                val result = client().execute(request, device.serial)
                if (result.exitCode == 0) onComplete() else onFailed()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFailed()
            }
        }
    }
}
