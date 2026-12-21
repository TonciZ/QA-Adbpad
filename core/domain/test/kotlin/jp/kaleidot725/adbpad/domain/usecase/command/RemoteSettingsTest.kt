package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.NormalCommand
import jp.kaleidot725.adbpad.domain.model.command.ScreenReader
import jp.kaleidot725.adbpad.domain.model.command.SettingsPage
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RemoteSettingsTest {
    private val tv = Device("tv:5555", state = DeviceState.DEVICE)
    private val other = "com.android.example/.OtherService"
    private val shell = SettingsShell()
    private val remote = RemoteSettingsUseCase(shell)

    @Test
    fun `TalkBack round trip preserves other services without writing the master switch`() =
        runBlocking {
            shell.services = other
            val settings = remote.load(tv)
            assertEquals(ScreenReader.TalkBack, settings.reader)
            assertTrue(remote.change(tv, settings, AccessibilityToggle.ScreenReader, true))
            assertEquals("$other:${ScreenReader.TalkBack.component}", shell.services)
            assertTrue(remote.change(tv, remote.load(tv), AccessibilityToggle.ScreenReader, false))
            assertEquals(other, shell.services)
            assertEquals(2, shell.writes)
        }

    @Test
    fun `full and abbreviated component names identify the same reader`() =
        runBlocking {
            shell.services = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService:$other"
            val settings = remote.load(tv)
            assertEquals(true, settings.toggles[AccessibilityToggle.ScreenReader])
            assertTrue(remote.change(tv, settings, AccessibilityToggle.ScreenReader, true))
            assertEquals(0, shell.writes)
            assertTrue(remote.change(tv, settings, AccessibilityToggle.ScreenReader, false))
            assertEquals(other, shell.services)
        }

    @Test
    fun `Fire TV uses Amazon pages and the installed VoiceView component`() =
        runBlocking {
            shell.reader = ScreenReader.VoiceView
            val settings = remote.load(tv)
            assertEquals(ScreenReader.VoiceView, settings.reader)
            assertEquals("com.amazon.device.settings.action.ACCESSIBILITY", settings.pages[SettingsPage.Accessibility])
            assertEquals("com.amazon.device.settings.action.ACCESSIBILITY_CLOSED_CAPTION", settings.pages[SettingsPage.Captions])
            assertFalse(AccessibilityToggle.Inversion in settings.toggles)
            assertFalse(SettingsPage.Developer in settings.pages)
            assertTrue(remote.change(tv, settings, AccessibilityToggle.ScreenReader, true))
            assertEquals("com.amazon.logan/.LoganAccessibilityService", shell.services)
            assertTrue(remote.change(tv, remote.load(tv), AccessibilityToggle.ScreenReader, false))
            assertEquals("", shell.services)
        }

    @Test
    fun `do not reuse settings on a different device or write malformed service lists`() =
        runBlocking {
            val settings = remote.load(tv)
            assertFalse(remote.change(tv.copy(serial = "other"), settings, AccessibilityToggle.ScreenReader, true))
            shell.services = "Permission denied"
            assertFalse(remote.change(tv, settings, AccessibilityToggle.ScreenReader, true))
            assertNull(RemoteSettingsUseCase.parseServices("example/.Test' invalid"))
            assertEquals(0, shell.writes)
        }

    private class SettingsShell : NormalCommandRepository {
        var reader = ScreenReader.TalkBack
        var services = "null"
        var writes = 0

        override suspend fun queryShell(
            device: Device,
            command: String,
        ): String =
            when {
                command.contains("query-services") -> reader.component
                command.startsWith("getprop") -> "SkyworthDigital"
                command.contains("DEVELOPMENT_SETTINGS") -> "com.amazon.tv.settings.v2/.compliance.CTSDummyIntentHandler"
                command.contains("resolve-activity") -> "com.android.settings/.Settings"
                command.contains("get secure enabled_accessibility_services") -> "$services\n__ADB_READ_OK__"
                command.endsWith("get secure accessibility_enabled") -> "1"
                command.startsWith("settings --user current get") -> "null\n__ADB_READ_OK__"
                command.startsWith("settings --user current put secure enabled_accessibility_services ") -> {
                    writes++
                    services = command.substringAfter("'").substringBeforeLast("'")
                    ""
                }
                else -> error(command)
            }

        override fun getCommands(): List<NormalCommand> = emptyList()

        override suspend fun sendCommand(
            device: Device,
            command: NormalCommand,
            onStart: suspend () -> Unit,
            onComplete: suspend (command: String, output: String) -> Unit,
            onFailed: suspend (command: String, output: String) -> Unit,
        ) = error("Unexpected command")

        override fun clear() = Unit
    }
}
