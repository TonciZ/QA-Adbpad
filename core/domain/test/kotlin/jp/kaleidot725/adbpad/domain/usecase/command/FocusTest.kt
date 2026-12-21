package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.command.FocusNode
import jp.kaleidot725.adbpad.domain.model.command.FocusScanner
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.awt.image.BufferedImage
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO

class FocusTest {
    private val button =
        FocusNode(visible = true, enabled = true, right = 50, bottom = 25, clickable = true, role = "android.widget.Button")
    private val data = FocusData(100, 100, attached = true, hasRoot = true, focus = button, nodes = listOf(button))

    @Test
    fun keepsOtherServicesAndDoesNotDuplicateHelper() {
        val existing = "com.example/.TalkBack:com.example.reader/.VoiceView"
        val joined = FocusUseCase.addService(existing)
        assertEquals("$existing:${FocusUseCase.SERVICE}", joined)
        assertEquals(joined, FocusUseCase.addService(joined))
        assertEquals(existing, FocusUseCase.removeService(joined))
        assertEquals(existing, FocusUseCase.removeService("$existing:com.tonciz.adbpad.focus/com.tonciz.adbpad.focus.FocusService"))
        assertEquals(FocusUseCase.SERVICE, FocusUseCase.addService("null"))
        assertThrows(IllegalStateException::class.java) { FocusUseCase.addService("permission denied") }
    }

    @Test
    fun onlyAttachedVisibleFocusCanBeCaptured() {
        assertTrue(data.active)
        assertFalse(data.copy(hasRoot = false).active)
        assertFalse(data.copy(attached = false).active)
        assertFalse(data.copy(focus = null).active)
        assertFalse(data.copy(focus = button.copy(left = 101, right = 155)).active)
        assertFalse(data.copy(focus = button.copy(visible = false)).active)
    }

    @Test
    fun parsesOnlyExplicitHelperResponses() {
        val json = """{"attached":true,"width":100,"height":120,"hasRoot":true,"focus":{"visible":true,"right":50,"bottom":25}}"""
        assertNull(FocusUseCase.parse("unavailable"))
        assertNull(FocusUseCase.parse(json))
        assertTrue(FocusUseCase.parse("SERVICE\r\n  QA_FOCUS_V1 $json\r\n")?.active == true)
    }

    @Test
    fun scannerUsesVisibleChildLabelsAndSkipsIndependentControls() {
        val child = button.copy(parent = 0, text = "Play", clickable = false, focusable = true)

        fun issues(node: FocusNode) = FocusScanner.scan(data.copy(nodes = listOf(button, node))).map { it.issue }
        assertTrue(issues(child).isEmpty())
        assertTrue(QaLabel.NoLabel in issues(child.copy(clickable = true)))
        assertTrue(QaLabel.KeyAccess in issues(child.copy(visible = false)))
    }

    @Test
    fun scannerFlagsSiblingsAndControlSemantics() {
        val toggle = button.copy(role = "android.widget.Switch", text = "Sound")
        val duplicate = toggle.copy(role = "android.view.View", text = "sound")
        val issues = FocusScanner.scan(data.copy(nodes = listOf(toggle, duplicate))).map { it.issue }
        assertEquals(2, issues.count { it == QaLabel.SameLabel })
        assertTrue(QaLabel.NoState in issues)
        assertTrue(QaLabel.GenericRole in issues)
    }

    @Test
    fun passwordDetailsAndOffscreenNodesAreExcludedFromReview() {
        val password = button.copy(text = "private", hint = "private", description = "private", password = true)
        assertFalse(password.details().contains("private"))
        assertFalse(password.title.contains("private"))
        val nodes = listOf(password, button.copy(enabled = false), button.copy(visible = false), button.copy(bottom = 0))
        assertTrue(FocusScanner.scan(data.copy(nodes = nodes)).isEmpty())
    }

    @Test
    fun evidenceIncludesReviewAndImageAndRejectsPreview(
        @TempDir dir: File,
    ) {
        val shot = File(dir, "test.png")
        ImageIO.write(BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB), "png", shot)
        val file = File(dir, "test.zip")
        ZipOutputStream(file.outputStream()).use {
            assertThrows(IllegalStateException::class.java) { FocusEvidence.append(it, shot, data.copy(preview = true)) }
            FocusEvidence.append(it, shot, data)
        }
        ZipFile(file).use { zip ->
            assertEquals(5, zip.size())
            val image = ImageIO.read(zip.getInputStream(zip.getEntry("annotated.png")))
            assertEquals(0x76FF03, image.getRGB(100, 15) and 0xffffff)
            assertTrue(
                zip
                    .getInputStream(zip.getEntry("review.txt"))
                    .reader()
                    .readText()
                    .contains(QaLabel.NoLabel.english),
            )
        }
    }
}
