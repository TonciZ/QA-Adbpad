package jp.kaleidot725.adbpad.data.local

import jp.kaleidot725.adbpad.domain.model.setting.WirelessAdbTarget
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DevicePreferencesTest {
    @Test
    fun `legacy address and saved devices survive a USB selection and disconnect`() {
        val json = """{"lastWirelessAdbTarget":{"host":"tv.local"},"savedWirelessDevices":[{"host":"tv.local"}]}"""
        val original = Json.decodeFromString<SettingFileCreator.Setting>(json)
        val tv = WirelessAdbTarget("tv.local")
        assertNull(original.selectedDeviceSerial)
        assertEquals(tv, original.lastWirelessAdbTarget)

        val selected = original.copy(selectedDeviceSerial = "phone01")
        val restored = Json.decodeFromString<SettingFileCreator.Setting>(Json.encodeToString(selected))
        assertEquals("phone01", restored.selectedDeviceSerial)
        assertEquals(tv, restored.lastWirelessAdbTarget)

        val disconnected = restored.copy(lastWirelessAdbTarget = WirelessAdbTarget())
        val restarted = Json.decodeFromString<SettingFileCreator.Setting>(Json.encodeToString(disconnected))
        assertEquals("phone01", restarted.selectedDeviceSerial)
        assertEquals(listOf(tv), restarted.savedWirelessDevices)
        assertEquals(WirelessAdbTarget(), restarted.lastWirelessAdbTarget)
    }
}
