package jp.kaleidot725.adbpad.domain.repository

object AdbBinary {
    suspend fun processBuilder(
        settingRepository: SettingRepository,
        vararg args: String,
    ): ProcessBuilder {
        val sdkPath = settingRepository.getSdkPath()
        return ProcessBuilder(listOf(sdkPath.adbExecutable, "-P", sdkPath.adbServerPort.toString()) + args)
    }
}
