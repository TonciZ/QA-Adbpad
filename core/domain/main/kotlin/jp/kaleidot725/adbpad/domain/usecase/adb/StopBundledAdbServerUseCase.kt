package jp.kaleidot725.adbpad.domain.usecase.adb

import jp.kaleidot725.adbpad.domain.repository.AdbBinary
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class StopBundledAdbServerUseCase(
    private val settingRepository: SettingRepository,
) {
    suspend operator fun invoke() {
        withContext(Dispatchers.IO) {
            try {
                if (!settingRepository.getSdkPath().usesBundledAdb) return@withContext
                val process = AdbBinary.processBuilder(settingRepository, "kill-server").start()
                if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val TIMEOUT_SECONDS = 3L
    }
}
