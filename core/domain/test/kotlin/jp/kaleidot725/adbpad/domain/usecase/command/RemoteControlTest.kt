package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.DeviceControlCommand
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.repository.DeviceControlCommandRepository
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RemoteControlTest {
    @Test
    fun `idle and errored media sessions do not expose playback keys`() {
        val sessions = "state=PlaybackState {state=ERROR(7), actions=0\nstate=PlaybackState {state=0, actions=6"
        assertTrue(GetRemoteControlsUseCase.playbackKeys(sessions).isEmpty())
        assertTrue(GetRemoteControlsUseCase.playbackKeys("Permission denied").isEmpty())
    }

    @Test
    fun `only the available actions of the active session appear`() {
        assertEquals(
            setOf(DeviceControlCommand.PlayPause, DeviceControlCommand.FastForward),
            GetRemoteControlsUseCase.playbackKeys("state=PlaybackState {state=PLAYING(3), position=0, actions=66"),
        )
        assertEquals(
            setOf(DeviceControlCommand.PlayPause, DeviceControlCommand.Rewind),
            GetRemoteControlsUseCase.playbackKeys("state=PlaybackState {state=2, actions=520"),
        )
        assertTrue(GetRemoteControlsUseCase.playbackKeys("state=PlaybackState {state=2, actions=2").isEmpty())
    }

    @Test
    fun `directions keep their serial and only authorized devices receive key events`() =
        runBlocking {
            val delivered = mutableListOf<Pair<String, Int>>()
            val repository =
                object : DeviceControlCommandRepository {
                    override suspend fun sendCommand(
                        device: Device,
                        command: DeviceControlCommand,
                        onStart: suspend () -> Unit,
                        onComplete: suspend () -> Unit,
                        onFailed: suspend () -> Unit,
                    ) {
                        delivered += device.serial to command.keyCode
                        onComplete()
                    }
                }
            val send = ExecuteDeviceControlCommandUseCase(repository)
            val tv = Device("tv:5555", state = DeviceState.DEVICE)
            assertFalse(send(tv.copy(state = DeviceState.UNAUTHORIZED), DeviceControlCommand.Center))
            assertFalse(send(tv.copy(state = DeviceState.OFFLINE), DeviceControlCommand.Back))
            assertTrue(send(tv, DeviceControlCommand.Right))
            assertTrue(send(tv, DeviceControlCommand.Center))
            assertTrue(send(tv, DeviceControlCommand.Back))
            assertEquals(listOf(tv.serial to 22, tv.serial to 23, tv.serial to 4), delivered)
        }
}
