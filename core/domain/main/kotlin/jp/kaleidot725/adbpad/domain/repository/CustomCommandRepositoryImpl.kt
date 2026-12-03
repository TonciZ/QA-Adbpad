package jp.kaleidot725.adbpad.domain.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.concurrent.thread

class CustomCommandRepositoryImpl(
    private val settingRepository: SettingRepository,
) : CustomCommandRepository {
    override suspend fun execute(
        args: List<String>,
        onOutput: suspend (String) -> Unit,
    ): Int =
        withContext(Dispatchers.IO) {
            val process =
                AdbBinary
                    .processBuilder(settingRepository, *args.toTypedArray())
                    .redirectErrorStream(true)
                    .start()
            val chunks = Channel<String>(CHUNK_BUFFER)
            try {
                process.outputStream.close()

                thread(isDaemon = true, name = "adb-custom-command-output") {
                    try {
                        process.inputStream.reader(Charsets.UTF_8).use { reader ->
                            val buffer = CharArray(READ_BUFFER)
                            while (true) {
                                val read = reader.read(buffer)
                                if (read < 0) break
                                if (chunks.trySendBlocking(String(buffer, 0, read)).isFailure) break
                            }
                        }
                    } catch (_: IOException) {
                    } finally {
                        chunks.close()
                    }
                }

                coroutineScope {
                    val pump = launch { for (chunk in chunks) onOutput(chunk.replace("\r", "")) }
                    val exitCode = runInterruptible { process.waitFor() }
                    withTimeoutOrNull(DRAIN_TIMEOUT) { pump.join() } ?: pump.cancel()
                    exitCode
                }
            } finally {
                chunks.cancel()
                process.destroyForcibly()
            }
        }

    companion object {
        private const val READ_BUFFER = 8192
        private const val CHUNK_BUFFER = 16
        private const val DRAIN_TIMEOUT = 1_000L
    }
}
