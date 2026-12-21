package jp.kaleidot725.adbpad.domain.model.setting

import kotlinx.serialization.Serializable

@Serializable
data class WirelessAdbTarget(
    val host: String = "",
    val port: Int = DEFAULT_PORT,
) {
    val serial: String get() = "$host:$port"

    companion object {
        const val DEFAULT_PORT = 5555

        fun parse(
            hostText: String,
            port: Int,
        ): WirelessAdbTarget {
            val text = hostText.trim().removePrefix("adb connect ").trim()
            val inline = text.count { it == ':' } == 1 || "]:" in text
            return if (inline) {
                WirelessAdbTarget(text.substringBeforeLast(':').trim(), parsePort(text.substringAfterLast(':')) ?: 0)
            } else {
                WirelessAdbTarget(text, port)
            }
        }

        fun fromFields(
            host: String,
            port: String,
        ): WirelessAdbTarget? {
            val number = parsePort(port) ?: return null
            return WirelessAdbTarget(host.trim(), number).takeIf { it.isValid }
        }

        private fun parsePort(text: String): Int? = text.takeIf { it.all { c -> c in '0'..'9' } }?.toIntOrNull()

        private val label = Regex("[A-Za-z0-9](?:[A-Za-z0-9_-]{0,61}[A-Za-z0-9])?")
    }

    val isValid: Boolean
        get() {
            if (port !in 1..65535 || host.isBlank() || host.length > 253) return false
            if (host.startsWith('[') && host.endsWith(']') && ':' in host) {
                return runCatching { java.net.URI("http://$host").host == host }.getOrDefault(false)
            }
            val parts = host.split('.')
            if (host.all { it in '0'..'9' || it == '.' }) {
                return parts.size == 4 && parts.all { it.length <= 3 && it.toIntOrNull() in 0..255 }
            }
            return parts.all(label::matches)
        }
}
