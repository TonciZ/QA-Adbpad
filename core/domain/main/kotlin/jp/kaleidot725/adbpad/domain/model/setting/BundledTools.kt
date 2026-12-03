package jp.kaleidot725.adbpad.domain.model.setting

import java.io.File

object BundledTools {
    private const val RESOURCES_DIR_PROPERTY = "compose.application.resources.dir"

    private val toolsDir: File? by lazy {
        System.getProperty(RESOURCES_DIR_PROPERTY)?.let { File(it, "tools") }?.takeIf { it.isDirectory }
    }

    val adb: File? by lazy { find("adb") }
    val scrcpy: File? by lazy { find("scrcpy") }

    private fun find(name: String): File? {
        val dir = toolsDir ?: return null
        val file = listOf("$name.exe", name).map { File(dir, it) }.firstOrNull { it.isFile } ?: return null
        if (!file.canExecute()) runCatching { file.setExecutable(true) }
        return file
    }
}
