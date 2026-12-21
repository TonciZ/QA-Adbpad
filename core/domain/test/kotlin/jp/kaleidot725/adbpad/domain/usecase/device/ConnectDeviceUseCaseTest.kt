package jp.kaleidot725.adbpad.domain.usecase.device

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import jp.kaleidot725.adbpad.domain.repository.DeviceConnectionRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ConnectDeviceUseCaseTest {
    private val target = WirelessAdbTarget("192.168.1.9")
    private val tv = Device(target.serial, "Fire TV", DeviceState.DEVICE)
    private val phone = Device("usb", "Phone", DeviceState.DEVICE)
    private val devices = MutableStateFlow(listOf(phone))
    private val calls = mutableListOf<String>()
    private var response = "connected to ${target.serial}"
    private val connection =
        object : DeviceConnectionRepository {
            override suspend fun connectDevice(
                host: String,
                port: Int,
            ): String {
                calls += "connect $host:$port"
                return response
            }

            override suspend fun disconnectDevice(
                host: String,
                port: Int,
            ): String {
                calls += "disconnect $host:$port"
                return "disconnected"
            }

            override suspend fun pairDevice(
                host: String,
                port: Int,
                code: String,
            ): String = error("unexpected pair")
        }
    private val connect = ConnectDeviceUseCase(connection)

    @Test
    fun `disconnect stale TV then wait for the requested serial even if phone is ready`() =
        runBlocking {
            devices.value = listOf(phone, tv.copy(state = DeviceState.OFFLINE))
            response = "already connected to ${target.serial}"
            val result = async(start = CoroutineStart.UNDISPATCHED) { connect(target, devices) }
            assertEquals(listOf("disconnect ${target.serial}", "connect ${target.serial}"), calls)
            assertFalse(result.isCompleted)
            devices.value = listOf(phone, tv)
            assertEquals(tv, withTimeout(1_000L) { result.await() })
        }

    @Test
    fun `authorization waits for approval and automatic reconnect leaves the prompt alone`() =
        runBlocking {
            devices.value = listOf(tv.copy(state = DeviceState.UNAUTHORIZED))
            assertNull(connect(target, devices, automatic = true))
            var prompted = false
            val result = async(start = CoroutineStart.UNDISPATCHED) { connect(target, devices) { prompted = true } }
            assertTrue(prompted)
            devices.value = listOf(tv)
            assertEquals(tv, withTimeout(1_000L) { result.await() })
            assertTrue(calls.isEmpty())
        }

    @Test
    fun `failure text never counts as success`() {
        response = "failed to connect to ${target.serial}"
        assertThrows(IllegalStateException::class.java) { runBlocking { connect(target, devices) } }
    }

    @Test
    fun `cancelled connection cannot claim a late arrival`() =
        runBlocking {
            val result = async(start = CoroutineStart.UNDISPATCHED) { connect(target, devices) }
            result.cancel()
            devices.value = listOf(tv)
            result.join()
            assertTrue(result.isCancelled)
        }

    @Test
    fun `only wireless interface addresses are offered for cable handoff`() {
        assertEquals("10.0.0.6", GetWifiAddressUseCase.wifiAddress("2: wlan0    inet 10.0.0.6/24 brd 10.0.0.255"))
        assertEquals("10.0.0.7", GetWifiAddressUseCase.wifiAddress("10.0.0.0/24 dev wlan1 proto kernel scope link src 10.0.0.7"))
        assertNull(GetWifiAddressUseCase.wifiAddress("1: lo inet 127.0.0.1/8\n2: rmnet0 inet 10.0.0.5/24"))
    }

    @Test
    fun `pairing codes preserve leading zeroes`() {
        assertTrue(PairDeviceUseCase.validCode("001234"))
        assertFalse(PairDeviceUseCase.validCode("1234"))
        assertFalse(PairDeviceUseCase.validCode("abc123"))
    }
}
