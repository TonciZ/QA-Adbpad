package jp.kaleidot725.adbpad.domain.usecase.update

import jp.kaleidot725.adbpad.domain.model.update.UpdateInfo
import jp.kaleidot725.adbpad.domain.repository.ScrcpyProcessRepository
import jp.kaleidot725.adbpad.domain.usecase.adb.StopBundledAdbServerUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

class DownloadAndInstallUpdateUseCase(
    private val scrcpyProcessRepository: ScrcpyProcessRepository,
    private val stopBundledAdbServerUseCase: StopBundledAdbServerUseCase,
) {
    val opensDownloadPage: Boolean = osName().let { !it.startsWith("windows") && !it.startsWith("mac") }

    suspend operator fun invoke(update: UpdateInfo): Boolean =
        withContext(Dispatchers.IO) {
            if (!running.compareAndSet(false, true)) return@withContext false
            try {
                if (opensDownloadPage) return@withContext openDownloadPage(update.htmlUrl)

                val fileName = update.downloadUrl.substringAfterLast("/")
                val isMsi = fileName.endsWith(".msi")
                val isDmg = fileName.endsWith(".dmg")
                if (!isMsi && !isDmg) return@withContext false

                val installer = File(System.getProperty("java.io.tmpdir"), fileName)
                if (!download(update.downloadUrl, installer)) return@withContext false

                if (isMsi) startWindowsInstaller(installer) else ProcessBuilder("open", installer.absolutePath).start()
                scrcpyProcessRepository.terminateAllProcesses()
                stopBundledAdbServerUseCase()

                kotlin.system.exitProcess(0)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            } finally {
                running.set(false)
            }
        }

    fun consumeLastInstallerExitCode(): Int? =
        try {
            val file = resultFile()
            if (!file.isFile) {
                null
            } else {
                val code = file.readText().trim().toIntOrNull()
                file.delete()
                code
            }
        } catch (_: Exception) {
            null
        }

    private fun download(
        url: String,
        target: File,
    ): Boolean {
        val client =
            HttpClient
                .newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(CONNECT_TIMEOUT)
                .build()
        val request =
            HttpRequest
                .newBuilder()
                .uri(URI.create(url))
                .timeout(DOWNLOAD_TIMEOUT)
                .GET()
                .build()
        target.delete()
        val response = client.send(request, HttpResponse.BodyHandlers.ofFile(target.toPath()))
        return response.statusCode() == 200 && target.length() > 0L
    }

    private fun openDownloadPage(url: String): Boolean =
        try {
            Desktop.getDesktop().browse(URI.create(url))
            true
        } catch (_: Exception) {
            ProcessBuilder("xdg-open", url).start()
            true
        }

    private fun startWindowsInstaller(installer: File) {
        val appExe = System.getProperty("jpackage.app-path").orEmpty()
        val installDir = File(appExe).parentFile?.absolutePath.orEmpty()
        val script = File(installer.parentFile, "qa-adbpad-update.cmd")
        resultFile().delete()
        script.writeText(
            listOf(
                "@echo off",
                "set SYS=%SystemRoot%\\System32",
                "set TRIES=0",
                ":wait",
                "\"%SYS%\\tasklist.exe\" /fi \"PID eq %~3\" 2>nul | \"%SYS%\\find.exe\" \"%~3\" >nul || goto install",
                "set /a TRIES+=1",
                "if %TRIES% geq 30 goto install",
                "\"%SYS%\\ping.exe\" -n 2 127.0.0.1 >nul",
                "goto wait",
                ":install",
                "if \"%~4\"==\"\" (\"%SYS%\\msiexec.exe\" /i \"%~1\" /passive /norestart) else (\"%SYS%\\msiexec.exe\" /i \"%~1\" /passive /norestart INSTALLDIR=\"%~4\")",
                "echo %ERRORLEVEL%> \"%~5\"",
                "if not \"%~2\"==\"\" if exist \"%~2\" start \"\" \"%~2\"",
                "",
            ).joinToString("\r\n"),
        )
        ProcessBuilder(
            "cmd",
            "/c",
            "call",
            script.absolutePath,
            installer.absolutePath,
            appExe,
            ProcessHandle.current().pid().toString(),
            installDir,
            resultFile().absolutePath,
        ).start()
    }

    private fun resultFile() = File(System.getProperty("java.io.tmpdir"), "qa-adbpad-update.result")

    companion object {
        private val CONNECT_TIMEOUT = Duration.ofSeconds(15)
        private val DOWNLOAD_TIMEOUT = Duration.ofMinutes(10)

        val INSTALLER_SUCCESS_CODES = setOf(0, 3010)

        private val running = AtomicBoolean(false)

        private fun osName() = System.getProperty("os.name").lowercase()
    }
}
