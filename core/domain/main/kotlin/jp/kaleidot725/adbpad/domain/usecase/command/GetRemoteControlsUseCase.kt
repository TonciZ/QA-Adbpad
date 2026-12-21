package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

class GetRemoteControlsUseCase(
    private val commands: NormalCommandRepository,
) {
    suspend fun hasVolume(device: Device): Boolean =
        query(device, "dumpsys audio | grep 'mUseFixedVolume='").trim() == "mUseFixedVolume=false"

    suspend fun playback(device: Device): Set<DeviceControlCommand> =
        playbackKeys(query(device, "dumpsys media_session | grep 'state=PlaybackState' | cut -c 1-240"))

    private suspend fun query(
        device: Device,
        command: String,
    ): String =
        try {
            withTimeoutOrNull(2_000L) { commands.queryShell(device, command) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ""
        }

    companion object {
        private const val PAUSED = 2
        private const val PLAYING = 3
        private const val ACTION_PAUSE = 2L
        private const val ACTION_PLAY = 4L
        private const val ACTION_REWIND = 8L
        private const val ACTION_FAST_FORWARD = 64L
        private const val ACTION_PLAY_PAUSE = 512L

        private val session = Regex("""state=(?:[A-Z_]+\()?(\d+)\)?.*?\bactions=(\d+)""")

        internal fun playbackKeys(output: String): Set<DeviceControlCommand> {
            for (line in output.lineSequence()) {
                val match = session.find(line) ?: continue
                val state = match.groupValues[1].toIntOrNull()
                if (state != PAUSED && state != PLAYING) continue
                val actions = match.groupValues[2].toLongOrNull() ?: continue
                val toggle = if (state == PAUSED) ACTION_PLAY else ACTION_PAUSE
                return buildSet {
                    if (actions and ACTION_REWIND != 0L) add(DeviceControlCommand.Rewind)
                    if (actions and (ACTION_PLAY_PAUSE or toggle) != 0L) add(DeviceControlCommand.PlayPause)
                    if (actions and ACTION_FAST_FORWARD != 0L) add(DeviceControlCommand.FastForward)
                }
            }
            return emptySet()
        }
    }
}
