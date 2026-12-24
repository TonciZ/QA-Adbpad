package jp.kaleidot725.adbpad.domain.usecase.adb

import com.malinskiy.adam.interactor.StartAdbInteractor
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class StartAdbUseCase(
    private val settingRepository: SettingRepository,
) {
    private val startLock = Mutex()

    suspend operator fun invoke(): Boolean =
        withContext(Dispatchers.IO + NonCancellable) {
            startLock.withLock {
                val sdkPath = settingRepository.getSdkPath()
                StartAdbInteractor().execute(
                    adbBinary = sdkPath.adbFile,
                    serverPort = sdkPath.adbServerPort,
                )
            }
        }
}
