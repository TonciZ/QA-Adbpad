package jp.kaleidot725.adbpad.domain.model.setting

import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class SdkPath(
    val adbDirectory: String = "",
    val adbServerPort: Int = 5037,
) {
    val adbFile: File?
        get() = customAdb ?: BundledTools.adb

    private val customAdb: File?
        get() = adbDirectory.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isFile }

    val adbExecutable: String
        get() = adbFile?.path ?: "adb"

    val usesBundledAdb: Boolean
        get() = customAdb == null && BundledTools.adb != null
}
