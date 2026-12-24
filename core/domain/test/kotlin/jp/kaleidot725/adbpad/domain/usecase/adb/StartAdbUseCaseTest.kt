package jp.kaleidot725.adbpad.domain.usecase.adb

import jp.kaleidot725.adbpad.domain.model.setting.SdkPath
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import java.util.stream.Collectors

class StartAdbUseCaseTest {
    @Test
    fun `second launch waits for the first adb even when its caller is cancelled`(
        @TempDir dir: File,
    ) = runBlocking(Dispatchers.IO) {
        val startAdb = StartAdbUseCase(settingsFor(slowAdb(dir)))
        val before = childProcesses()
        val most = AtomicInteger()
        val watch =
            launch {
                while (isActive) {
                    most.accumulateAndGet((childProcesses() - before).size, ::maxOf)
                    delay(10)
                }
            }
        val first = launch { startAdb() }
        delay(300)
        first.cancel()
        assertTrue(startAdb())
        watch.cancel()
        assertEquals(1, most.get())
    }

    private fun childProcesses(): Set<Long> =
        ProcessHandle
            .current()
            .children()
            .map { it.pid() }
            .collect(Collectors.toSet())

    private fun slowAdb(dir: File): File {
        val windows = System.getProperty("os.name").startsWith("Windows")
        return File(dir, if (windows) "adb.cmd" else "adb").apply {
            writeText(if (windows) "@ping -n 2 127.0.0.1 >nul\r\n" else "#!/bin/sh\nsleep 1\n")
            setExecutable(true)
        }
    }

    private fun settingsFor(adb: File): SettingRepository =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SettingRepository::class.java)) { _, method, _ ->
            check(method.name == "getSdkPath")
            SdkPath(adb.path)
        } as SettingRepository
}
