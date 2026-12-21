package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.os.OSContext
import jp.kaleidot725.adbpad.domain.repository.AdbBinary
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.RandomAccessFile
import java.io.StringReader
import java.nio.file.Files
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class QaCapture(
    private val commands: NormalCommandRepository,
    private val settings: SettingRepository,
) {
    private suspend fun shell(
        device: Device,
        cmd: String,
    ) = withTimeout(12_000) { commands.queryShell(device, cmd).trim() }

    private fun path() = "/data/local/tmp/qa-${UUID.randomUUID()}"

    private fun output(
        device: Device,
        extension: String,
    ): File {
        val folder = File(OSContext.resolveOSContext().directory, "evidence")
        check(folder.isDirectory || folder.mkdirs())
        val name = device.displayName.replace(Regex("[^A-Za-z0-9.-]"), "_").take(50)
        return File(folder, "QA-$name-${System.currentTimeMillis()}.$extension")
    }

    suspend fun focused(device: Device): String? {
        if (shell(device, "settings --user current get secure accessibility_enabled") != "0") return null
        val file = path() + ".xml"
        val xml = shell(device, "trap 'rm -f $file' EXIT; timeout 8 uiautomator dump $file >/dev/null && cat $file")
        if (!xml.startsWith("<?xml") && !xml.startsWith("<hierarchy")) return null
        return focusedNode(xml)
    }

    suspend fun evidenceAvailable(device: Device): Boolean {
        val result = shell(device, "logcat -d -t 1 | wc -c; screencap -p | wc -c")
        val sizes = result.lines().mapNotNull { it.trim().toIntOrNull() }
        return sizes.size == 2 && sizes.first() > 0 && sizes.last() > 128 && foreground(device).isNotBlank()
    }

    private suspend fun foreground(device: Device) = shell(device, "dumpsys window | grep -m 1 'mCurrentFocus=Window{'")

    private suspend fun waitFor(
        process: Process,
        timeout: Long,
    ) {
        try {
            withTimeout(timeout) {
                while (process.isAlive) delay(100)
                check(process.exitValue() == 0)
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    suspend fun evidence(
        device: Device,
        focus: FocusData? = null,
        verify: suspend () -> Boolean = { true },
    ): File =
        withContext(Dispatchers.IO) {
            val file = output(device, "zip")
            val png = Files.createTempFile(file.parentFile.toPath(), "capture-", ".png").toFile()
            try {
                val window = foreground(device)
                check(window.isNotBlank())
                val capture =
                    AdbBinary
                        .processBuilder(settings, "-s", device.serial, "exec-out", "screencap", "-p")
                        .redirectOutput(png)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                waitFor(capture, 15_000)
                check(
                    png.length() > 128 &&
                        png.inputStream().use { it.readNBytes(8) }.contentEquals(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)),
                )
                if (focus != null) check(verify())
                val info =
                    shell(
                        device,
                        "getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.display.id",
                    )
                val logs = shell(device, "logcat -d -t 250 -v threadtime")
                check(info.isNotBlank() && logs.isNotBlank())
                ZipOutputStream(file.outputStream().buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry("screenshot.png"))
                    png.inputStream().use { it.copyTo(zip) }
                    zip.putNextEntry(ZipEntry("device.txt"))
                    zip.write(
                        "Device: ${device.displayName}\nSerial: ${device.serial}\n$window\nManufacturer / model / Android / SDK / build:\n$info\n"
                            .toByteArray(),
                    )
                    zip.putNextEntry(ZipEntry("logcat.txt"))
                    zip.write(logs.toByteArray())
                    if (focus != null) FocusEvidence.append(zip, png, focus)
                }
                file
            } catch (e: Exception) {
                file.delete()
                throw e
            } finally {
                png.delete()
            }
        }

    suspend fun videoAvailable(device: Device): Boolean {
        val file = path() + ".mp4"
        val result =
            shell(device, "trap 'rm -f $file' EXIT; screenrecord --size 1280x720 --time-limit 1 $file >/dev/null 2>&1 && wc -c < $file")
        return (result.trim().toLongOrNull() ?: 0) > 1024
    }

    suspend fun video(
        device: Device,
        stop: Deferred<Unit>,
        started: () -> Unit,
    ): File =
        withContext(Dispatchers.IO) {
            val remote = path() + ".mp4"
            val file = output(device, "mp4")
            val command = "echo \$\$ > $remote.pid; exec screenrecord --size 1280x720 --time-limit 120 $remote"
            val process =
                AdbBinary
                    .processBuilder(settings, "-s", device.serial, "shell", command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()

            suspend fun interrupt() {
                shell(
                    device,
                    "p=\$(cat $remote.pid); [ -n \"\$p\" ] && tr '\\000' '\\n' < /proc/\$p/cmdline | grep -Fxq '$remote' && kill -2 \"\$p\"",
                )
            }
            try {
                delay(850)
                check(process.isAlive)
                started()
                withTimeout(125_000) {
                    while (process.isAlive && !stop.isCompleted) delay(120)
                }
                if (process.isAlive) interrupt()
                waitFor(process, 8_000)
                val pull =
                    AdbBinary
                        .processBuilder(settings, "-s", device.serial, "pull", remote, file.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                waitFor(pull, 45_000)
                check(isFinalized(file))
                file
            } catch (e: Exception) {
                file.delete()
                throw e
            } finally {
                withContext(NonCancellable) {
                    if (process.isAlive) {
                        runCatching { interrupt() }
                        process.destroyForcibly()
                    }
                    runCatching { shell(device, "rm -f $remote $remote.pid") }
                }
            }
        }

    companion object {
        internal fun isFinalized(file: File): Boolean =
            RandomAccessFile(file, "r").use { input ->
                val atoms = mutableSetOf<String>()
                while (input.filePointer + 8 <= input.length()) {
                    val start = input.filePointer
                    val size = input.readInt().toLong() and 0xffffffffL
                    val type = ByteArray(4).also(input::readFully).decodeToString()
                    val length = if (size == 1L) input.readLong() else size
                    if (length < 8 || length > input.length() - start) return false
                    if (type != "mdat" || length > 16) atoms += type
                    input.seek(start + length)
                }
                atoms.containsAll(listOf("ftyp", "moov", "mdat"))
            }

        internal fun focusedNode(xml: String): String? {
            val parser =
                DocumentBuilderFactory
                    .newInstance()
                    .apply {
                        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                        isExpandEntityReferences = false
                    }.newDocumentBuilder()
            val nodes = parser.parse(InputSource(StringReader(xml))).getElementsByTagName("node")
            val focused =
                (0 until nodes.length)
                    .asSequence()
                    .map { nodes.item(it) as Element }
                    .firstOrNull { it.getAttribute("focused") == "true" } ?: return null
            val keys = listOf("class", "resource-id", "text", "content-desc", "bounds", "clickable", "enabled", "checked", "selected")
            return keys
                .mapNotNull { key ->
                    val value = focused.getAttribute(key)
                    if (value.isBlank() ||
                        (focused.getAttribute("password") == "true" && key in listOf("text", "content-desc"))
                    ) {
                        null
                    } else {
                        "$key  ${value.take(300)}"
                    }
                }.joinToString("\n")
                .ifBlank { null }
        }
    }
}
