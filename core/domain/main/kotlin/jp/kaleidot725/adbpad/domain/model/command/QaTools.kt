package jp.kaleidot725.adbpad.domain.model.command

import kotlinx.serialization.Serializable

@Serializable
data class NavigationStep(
    val key: DeviceControlCommand,
    val delayMs: Long,
) {
    companion object {
        const val LIMIT = 80
        val allowed =
            setOf(
                DeviceControlCommand.Up,
                DeviceControlCommand.Down,
                DeviceControlCommand.Left,
                DeviceControlCommand.Right,
                DeviceControlCommand.Center,
                DeviceControlCommand.Back,
                DeviceControlCommand.Home,
                DeviceControlCommand.Menu,
            )
    }
}

@Serializable
data class DisplaySettings(
    val font: String? = null,
    val animations: List<String> = emptyList(),
) {
    val reduced get() = animations.size == 3 && animations.all { it.toFloatOrNull() == 0f }
}

@Serializable
data class AccessibilitySnapshot(
    val display: DisplaySettings,
    val toggles: Map<AccessibilityToggle, Boolean>,
    val reader: String?,
    val savedAt: Long,
)

@Serializable
data class QaProfile(
    val snapshot: AccessibilitySnapshot? = null,
    val motionBackup: List<String> = emptyList(),
    val steps: List<NavigationStep> = emptyList(),
)

data class QaCapabilities(
    val serial: String,
    val identity: String,
    val display: DisplaySettings,
    val apps: List<String>,
    val links: Boolean,
    val evidence: Boolean,
    val video: Boolean,
    val focus: Boolean,
    val navigation: Boolean,
    val accessibility: Boolean,
)

sealed interface QaOperation {
    data object Scan : QaOperation

    data object Evidence : QaOperation

    data object Inspect : QaOperation

    data object StartVideo : QaOperation

    data object StopVideo : QaOperation

    data object StartSequence : QaOperation

    data object StopSequence : QaOperation

    data object StopReplay : QaOperation

    data class Replay(
        val secondSerial: String? = null,
    ) : QaOperation

    data class Restart(
        val component: String,
    ) : QaOperation

    data class Resolve(
        val uri: String,
    ) : QaOperation

    data class Launch(
        val uri: String,
        val component: String,
    ) : QaOperation

    data class Font(
        val scale: String,
    ) : QaOperation

    data object Motion : QaOperation

    data object Save : QaOperation

    data object Restore : QaOperation
}
