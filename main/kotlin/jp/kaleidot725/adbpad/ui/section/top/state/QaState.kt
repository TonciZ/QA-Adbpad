package jp.kaleidot725.adbpad.ui.section.top.state

import jp.kaleidot725.adbpad.domain.model.command.NavigationStep
import jp.kaleidot725.adbpad.domain.model.command.QaCapabilities
import jp.kaleidot725.adbpad.domain.model.command.QaOperation
import jp.kaleidot725.adbpad.domain.model.command.QaProfile
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import java.io.File

data class QaState(
    val serial: String = "",
    val capabilities: QaCapabilities? = null,
    val profile: QaProfile = QaProfile(),
    val peers: List<Device> = emptyList(),
    val busy: QaOperation? = null,
    val message: QaLabel? = null,
    val detail: String = "",
    val file: File? = null,
    val video: Boolean = false,
    val recording: Boolean = false,
    val steps: List<NavigationStep> = emptyList(),
    val link: String = "",
    val handlers: List<String> = emptyList(),
)
