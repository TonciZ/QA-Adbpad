package jp.kaleidot725.adbpad.domain.usecase.app

import jp.kaleidot725.adbpad.domain.repository.ScrcpyProcessRepository
import jp.kaleidot725.adbpad.domain.usecase.adb.StopBundledAdbServerUseCase
import kotlinx.coroutines.runBlocking
import kotlin.system.exitProcess

class ShutdownAppUseCase(
    private val scrcpyProcessRepository: ScrcpyProcessRepository,
    private val stopBundledAdbServerUseCase: StopBundledAdbServerUseCase,
) {
    operator fun invoke() {
        scrcpyProcessRepository.terminateAllProcesses()
        runBlocking { stopBundledAdbServerUseCase() }

        println("Application shutdown complete.")

        exitProcess(0)
    }
}
