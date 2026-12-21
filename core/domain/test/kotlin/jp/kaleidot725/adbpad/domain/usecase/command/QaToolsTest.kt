package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.AccessibilitySnapshot
import jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle
import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.command.DisplaySettings
import jp.kaleidot725.adbpad.domain.model.command.NavigationStep
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.DataOutputStream
import java.io.File

class QaToolsTest {
    @Test
    fun `exclude the Fire TV channel handler that opens Home only on the affected release`() {
        val handlers = listOf("com.amazon.firetv.youtube/dev.cobalt.app.MainActivity", "com.amazon.cloud9/.Browser")
        assertTrue(QaToolsUseCase.isChannel("https://www.youtube.com/@AndroidDevelopers"))
        assertTrue(QaToolsUseCase.isChannel("https://youtube.com/channel/UCExample"))
        assertFalse(QaToolsUseCase.isChannel("https://youtube.com/watch?v=abc"))
        assertFalse(QaToolsUseCase.isChannel("https://other.example/channel/UCExample"))
        assertEquals(handlers.takeLast(1), QaToolsUseCase.channelHandlers(handlers, "versionName=24.40.r2.v84.0"))
        assertEquals(handlers, QaToolsUseCase.channelHandlers(handlers, "versionName=25.0"))
    }

    @Test
    fun `only real launchable components are offered`() {
        val raw =
            """
            com.android.tv.frameworkpackagestubs/.BrowserStub
            com.amazon.tv.intentsupport/.TvIntentSupporter
            com.android/.ResolverActivity
            Permission denied
            org.demo/.Main
            org.demo/.Main
            malformed/.Main;xxx
            """.trimIndent()
        assertEquals(listOf("org.demo/.Main"), QaToolsUseCase.components(raw))
    }

    @Test
    fun `links support custom schemes and query parameters but never shell quotes`() {
        assertTrue(QaToolsUseCase.validLink("https://example.org/a?x=1&b=2"))
        assertTrue(QaToolsUseCase.validLink("myapp://search?q=Hello%20World"))
        listOf("", "hello", "file:///data/tmp", "javascript:void(0)", "x://a'b", "https://x/\n", "content://x").forEach {
            assertFalse(QaToolsUseCase.validLink(it))
        }
    }

    @Test
    fun `inspect focus only and redact password text`() {
        val xml =
            """<hierarchy><node focused="false" text="other"/><node focused="true" resource-id="id1" text="secret" content-desc="abcd" password="true"/></hierarchy>"""
        assertEquals("resource-id  id1", QaCapture.focusedNode(xml))
        assertNull(QaCapture.focusedNode("<hierarchy/>"))
    }

    @Test
    fun `read accessible labels with escaped characters`() {
        val xml = """<hierarchy><node focused="true" content-desc="Next &amp; play" enabled="true"/></hierarchy>"""
        assertEquals("content-desc  Next & play\nenabled  true", QaCapture.focusedNode(xml))
    }

    @Test
    fun `preserve unset animation values and distinguish from reduced motion`() {
        val fire = listOf("1.0", "1.0", "null")
        assertTrue(QaToolsUseCase.validMotion(fire))
        assertFalse(DisplaySettings(animations = fire).reduced)
        assertTrue(DisplaySettings(animations = listOf("0", "0.0", "0")).reduced)
        assertFalse(QaToolsUseCase.validMotion(listOf("1", "1", "Permission denied")))
        assertFalse(QaToolsUseCase.validMotion(List(3) { "null" }))
        assertFalse(QaToolsUseCase.validScale("1.0;echo bad"))
    }

    @Test
    fun `restore an unset Fire TV animation setting without the unsupported user flag`() {
        val key = "global animator_duration_scale"
        assertEquals("settings delete $key", QaToolsUseCase.settingCommand(key, "null"))
        assertEquals("settings --user current put system font_scale 1.0", QaToolsUseCase.settingCommand("system font_scale", "1.0"))
    }

    @Test
    fun `different readers and missing switches prevent restoration`() {
        val saved = AccessibilitySnapshot(DisplaySettings("1.0"), mapOf(AccessibilityToggle.ScreenReader to false), "TalkBack", 1L)
        assertTrue(QaToolsUseCase.compatible(saved, saved.copy(display = DisplaySettings("1.3"))))
        assertFalse(QaToolsUseCase.compatible(saved, saved.copy(reader = "VoiceView")))
        assertFalse(QaToolsUseCase.compatible(saved, saved.copy(toggles = emptyMap())))
        assertFalse(QaToolsUseCase.compatible(saved, saved.copy(display = DisplaySettings())))
    }

    @Test
    fun `reject unsafe keys and invalid recordings before replay`() {
        val step = NavigationStep(DeviceControlCommand.Right, 250L)
        assertTrue(QaToolsUseCase.validSteps(listOf(step)))
        assertFalse(QaToolsUseCase.validSteps(emptyList()))
        assertFalse(QaToolsUseCase.validSteps(List(81) { step }))
        assertFalse(QaToolsUseCase.validSteps(listOf(step.copy(delayMs = -1))))
        assertFalse(QaToolsUseCase.validSteps(listOf(step.copy(key = DeviceControlCommand.Power))))
    }

    @Test
    fun `reject incomplete video files`(
        @TempDir dir: File,
    ) {
        val file = File(dir, "test.mp4")
        DataOutputStream(file.outputStream()).use {
            it.writeInt(8)
            it.writeBytes("ftyp")
            it.writeInt(24)
            it.writeBytes("mdat")
            it.write(ByteArray(16))
        }
        assertFalse(QaCapture.isFinalized(file))
        DataOutputStream(java.io.FileOutputStream(file, true)).use {
            it.writeInt(8)
            it.writeBytes("moov")
        }
        assertTrue(QaCapture.isFinalized(file))
    }
}
