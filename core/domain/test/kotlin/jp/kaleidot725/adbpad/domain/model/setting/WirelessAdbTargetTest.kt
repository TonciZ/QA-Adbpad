package jp.kaleidot725.adbpad.domain.model.setting

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WirelessAdbTargetTest {
    @Test
    fun `plain ip uses the given port`() {
        assertEquals(WirelessAdbTarget("192.168.1.5", 5555), WirelessAdbTarget.parse(" 192.168.1.5 ", 5555))
    }

    @Test
    fun `port in the text wins`() {
        assertEquals(WirelessAdbTarget("192.168.1.5", 4321), WirelessAdbTarget.parse("192.168.1.5:4321", 5555))
    }

    @Test
    fun `pasted adb connect line is understood`() {
        assertEquals(WirelessAdbTarget("10.0.0.2", 5555), WirelessAdbTarget.parse("adb connect 10.0.0.2:5555", 1))
    }

    @Test
    fun `invalid pasted endpoints and fields cannot silently use 5555`() {
        for (port in listOf("", "0", "65536", "555X", "-1", "+1", "443:5555")) {
            assertNull(WirelessAdbTarget.fromFields("phone.local", port))
        }
        for (host in listOf("", "999.1.2.3", "192.168.1", "tv:5555", "adb pair host", "http://tv")) {
            assertNull(WirelessAdbTarget.fromFields(host, "5555"))
        }
        assertEquals(false, WirelessAdbTarget.parse("tv:abc", 5555).isValid)
        assertEquals(WirelessAdbTarget("test-tv.local", 65535), WirelessAdbTarget.fromFields("test-tv.local", "65535"))
        assertEquals(WirelessAdbTarget("[::1]", 1), WirelessAdbTarget.parse("[::1]:1", 5555))
    }
}
