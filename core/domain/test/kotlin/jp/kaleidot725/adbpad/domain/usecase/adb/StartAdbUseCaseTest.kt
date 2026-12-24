package jp.kaleidot725.adbpad.domain.usecase.adb

import jp.kaleidot725.adbpad.domain.model.setting.SdkPath
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import java.util.stream.Collectors
import kotlin.time.Duration.Companion.seconds

class StartAdbUseCaseTest {
    @Test
    fun `second launch waits for the first adb even when its caller is cancelled`(
        @TempDir dir: File,
    ) = runBlocking(Dispatchers.IO) {
        val startAdb = StartAdbUseCase(settingsFor(adbTaking(1, dir)))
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

    @Test
    fun `adb that never ends does not block the next launch`(
        @TempDir dir: File,
    ) = runBlocking(Dispatchers.IO) {
        val before = childProcesses()
        val startAdb = StartAdbUseCase(settingsFor(adbTaking(60, dir), adbTaking(1, dir)), timeLimit = 5.seconds)
        val first = startAdb()
        (childProcesses() - before).forEach(::stop)
        assertFalse(first)
        assertTrue(startAdb())
    }

    private fun childProcesses(): Set<Long> =
        ProcessHandle
            .current()
            .children()
            .map { it.pid() }
            .collect(Collectors.toSet())

    private fun stop(pid: Long) =
        ProcessHandle.of(pid).ifPresent { process ->
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly()
        }

    private fun adbTaking(
        seconds: Int,
        dir: File,
    ): File {
        val windows = System.getProperty("os.name").startsWith("Windows")
        return File(dir, if (windows) "adb$seconds.cmd" else "adb$seconds").apply {
            writeText(if (windows) "@ping -n ${seconds + 1} 127.0.0.1 >nul\r\n" else "#!/bin/sh\nsleep $seconds\n")
            setExecutable(true)
        }
    }

    private fun settingsFor(vararg adbs: File): SettingRepository {
        val left = adbs.toMutableList()
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SettingRepository::class.java)) { _, method, _ ->
            check(method.name == "getSdkPath")
            SdkPath((if (left.size > 1) left.removeAt(0) else left.single()).path)
        } as SettingRepository
    }
}
