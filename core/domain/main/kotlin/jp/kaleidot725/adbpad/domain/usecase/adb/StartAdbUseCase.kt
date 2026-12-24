package jp.kaleidot725.adbpad.domain.usecase.adb

import com.malinskiy.adam.interactor.StartAdbInteractor
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class StartAdbUseCase(
    private val settingRepository: SettingRepository,
    private val timeLimit: Duration = 20.seconds,
) {
    private val startLock = Mutex()

    suspend operator fun invoke(): Boolean =
        withContext(Dispatchers.IO + NonCancellable) {
            startLock.withLock {
                val sdkPath = settingRepository.getSdkPath()
                withTimeoutOrNull(timeLimit) {
                    StartAdbInteractor().execute(
                        adbBinary = sdkPath.adbFile,
                        serverPort = sdkPath.adbServerPort,
                    )
                } ?: false
            }
        }
}
