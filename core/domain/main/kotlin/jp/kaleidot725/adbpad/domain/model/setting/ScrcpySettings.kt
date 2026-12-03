package jp.kaleidot725.adbpad.domain.model.setting

import kotlinx.serialization.Serializable

@Serializable
data class ScrcpySettings(
    val binaryPath: String = "",
) {
    val executable: String
        get() =
            binaryPath.takeIf { it.isNotBlank() && java.io.File(it).isFile }
                ?: BundledTools.scrcpy?.path
                ?: binaryPath
}
