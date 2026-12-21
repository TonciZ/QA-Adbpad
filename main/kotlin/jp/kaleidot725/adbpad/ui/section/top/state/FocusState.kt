package jp.kaleidot725.adbpad.ui.section.top.state

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.command.FocusFinding
import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import jp.kaleidot725.adbpad.domain.usecase.command.FocusUseCase
import java.io.File

enum class FocusPanel { Live, History, Tree, Scan }

sealed interface FocusAction {
    data object Start : FocusAction

    data object Stop : FocusAction

    data object Clear : FocusAction

    data object Save : FocusAction

    data object Retry : FocusAction

    data class Show(
        val panel: FocusPanel,
    ) : FocusAction

    data class Mark(
        val index: Int,
        val signature: Int,
    ) : FocusAction
}

data class FocusState(
    val serial: String = "",
    val support: FocusUseCase.Support? = null,
    val busy: Boolean = false,
    val live: FocusData? = null,
    val tree: FocusData? = null,
    val findings: List<FocusFinding> = emptyList(),
    val panel: FocusPanel = FocusPanel.Live,
    val capture: Boolean = false,
    val message: QaLabel? = null,
    val file: File? = null,
)
