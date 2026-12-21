package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.RemoteSettings
import jp.kaleidot725.adbpad.domain.model.command.ScreenReader
import jp.kaleidot725.adbpad.domain.model.command.SettingsPage
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import kotlinx.coroutines.delay

class RemoteSettingsUseCase(
    private val commands: NormalCommandRepository,
) {
    private suspend fun shell(
        device: Device,
        command: String,
    ): String {
        require(device.isReady)
        return commands.queryShell(device, command).trim()
    }

    suspend fun load(device: Device): RemoteSettings {
        val serviceAction = "android.accessibilityservice.AccessibilityService"
        val services = shell(device, "cmd package query-services --brief --components --user current -a $serviceAction")
        val reader = ScreenReader.entries.firstOrNull { services.lineSequence().any(it::matches) }
        val amazon = reader == ScreenReader.VoiceView || shell(device, "getprop ro.product.manufacturer").equals("Amazon", true)
        val pages =
            buildMap {
                for (page in SettingsPage.entries) {
                    val action = if (amazon) page.amazonAction else page.androidAction
                    val resolved = shell(device, "cmd package resolve-activity --brief --components --user current -a $action")
                    if (component.matches(resolved) && !resolved.contains("Dummy", true)) put(page, action)
                }
            }
        val toggles =
            buildMap {
                for (toggle in AccessibilityToggle.entries) {
                    val raw = read(device, toggle)
                    if (toggle == AccessibilityToggle.ScreenReader) {
                        if (reader != null) parseServices(raw)?.let { put(toggle, it.any(reader::matches)) }
                    } else if (raw == "0" || raw == "1") {
                        put(toggle, raw == "1")
                    }
                }
            }
        return RemoteSettings(device.serial, reader, toggles, pages)
    }

    suspend fun open(
        device: Device,
        page: SettingsPage,
        settings: RemoteSettings,
    ): Boolean {
        if (device.serial != settings.serial) return false
        val action = settings.pages[page] ?: return false
        if (action != page.androidAction && action != page.amazonAction) return false
        val result = shell(device, "am start --user current -a $action")
        return result.contains("Starting:") && !result.contains("Error", true) && !result.contains("Exception", true)
    }

    private suspend fun read(
        device: Device,
        toggle: AccessibilityToggle,
    ): String {
        val result = shell(device, "settings --user current get secure ${toggle.setting} && echo __ADB_READ_OK__")
        check(result.endsWith("__ADB_READ_OK__"))
        return result.removeSuffix("__ADB_READ_OK__").trim()
    }

    suspend fun change(
        device: Device,
        settings: RemoteSettings,
        toggle: AccessibilityToggle,
        enabled: Boolean,
    ): Boolean {
        if (device.serial != settings.serial || toggle !in settings.toggles) return false
        val before = read(device, toggle)
        val value =
            if (toggle == AccessibilityToggle.ScreenReader) {
                val reader = settings.reader ?: return false
                val services = parseServices(before) ?: return false
                if (services.any(reader::matches) == enabled) return true
                val updated = if (enabled) services + reader.component else services.filterNot(reader::matches)
                updated.joinToString(":")
            } else {
                if (before != "0" && before != "1") return false
                if (enabled) "1" else "0"
            }
        val output = shell(device, "settings --user current put secure ${toggle.setting} '$value'")
        if (output.isNotBlank()) return false
        for (attempt in 0..5) {
            delay(180L)
            val actual = read(device, toggle)
            if (toggle == AccessibilityToggle.ScreenReader) {
                val reader = settings.reader ?: return false
                val services = parseServices(actual) ?: continue
                if (services.any(reader::matches) != enabled) continue
                if (enabled && shell(device, "settings --user current get secure accessibility_enabled") != "1") continue
                return services.filterNot(reader::matches) == parseServices(before)?.filterNot(reader::matches)
            } else if (actual == value) {
                return true
            }
        }
        return false
    }

    companion object {
        private val component = Regex("""[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+""")

        internal fun parseServices(value: String): List<String>? {
            if (value.isBlank() || value == "null") return emptyList()
            return value.split(':').filter { it.isNotEmpty() }.takeIf { it.all(component::matches) }
        }
    }
}
