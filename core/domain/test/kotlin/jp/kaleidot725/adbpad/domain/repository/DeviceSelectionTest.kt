package jp.kaleidot725.adbpad.domain.repository

import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeviceSelectionTest {
    private val usb = Device("phone", "Pixel", DeviceState.DEVICE)
    private val tv = Device("192.168.1.12:5555", "TV", DeviceState.DEVICE)

    @Test
    fun `first poll prefers a ready device and never silently switches on unplug`() {
        val selection = DeviceSelection(null)
        assertEquals(usb, selection.resolve(listOf(tv.copy(state = DeviceState.OFFLINE), usb)))
        assertNull(selection.resolve(listOf(tv)))
        assertEquals(usb.serial, selection.serial)
        assertEquals(usb, selection.resolve(listOf(tv, usb)))
    }

    @Test
    fun `remembered serial wins regardless of arrival order and state changes are visible`() {
        val selection = DeviceSelection(tv.serial)
        val waiting = tv.copy(state = DeviceState.UNAUTHORIZED)
        val renamed = tv.copy(name = "Fire TV")
        assertNull(selection.resolve(listOf(usb)))
        assertEquals(waiting, selection.resolve(listOf(usb, waiting)))
        assertEquals(renamed, selection.resolve(listOf(usb, renamed)))
        assertEquals(tv.copy(state = DeviceState.OFFLINE), selection.resolve(listOf(tv.copy(state = DeviceState.OFFLINE))))
    }

    @Test
    fun `recognizes common adb transports without calling emulators USB`() {
        assertTrue(usb.isUsb)
        assertTrue(tv.isNetwork)
        assertFalse(usb.copy(serial = "emulator-5554").isUsb)
        assertTrue(usb.copy(serial = "adb-serial-xyz._adb-tls-connect._tcp").isNetwork)
    }
}
