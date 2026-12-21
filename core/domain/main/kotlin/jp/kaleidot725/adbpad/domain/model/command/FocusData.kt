package jp.kaleidot725.adbpad.domain.model.command

import jp.kaleidot725.adbpad.domain.model.language.QaLabel
import kotlinx.serialization.Serializable

@Serializable
data class FocusNode(
    val pkg: String = "",
    val role: String = "",
    val id: String = "",
    val text: String = "",
    val description: String = "",
    val hint: String = "",
    val password: Boolean = false,
    val visible: Boolean = false,
    val enabled: Boolean = false,
    val clickable: Boolean = false,
    val focusable: Boolean = false,
    val focused: Boolean = false,
    val accessibilityFocused: Boolean = false,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val selected: Boolean = false,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
    val time: Long = 0,
    val sequence: Int = 0,
    val parent: Int = -1,
    val depth: Int = 0,
) {
    val label get() = if (password) "" else description.ifBlank { text.ifBlank { hint } }
    val title get() = label.ifBlank { id.substringAfterLast('/').ifBlank { role.substringAfterLast('.') } }
    val bounds get() = "[$left,$top][$right,$bottom]"
    val signature get() = "$pkg|$id|$role|$text|$description".hashCode()

    fun onScreen(data: FocusData) =
        visible && left < right && top < bottom && left < data.width && top < data.height && right > 0 && bottom > 0

    fun details() =
        buildString {
            appendLine(pkg)
            appendLine(role)
            if (id.isNotBlank()) appendLine(id)
            if (!password) {
                if (description.isNotBlank()) appendLine("content-desc  $description")
                if (text.isNotBlank()) appendLine("text  $text")
                if (hint.isNotBlank()) appendLine("hint  $hint")
            }
            appendLine("bounds  $bounds")
            appendLine("clickable  $clickable · focusable  $focusable")
            appendLine("enabled  $enabled · selected  $selected")
            if (checkable) appendLine("checked  $checked")
            append("focused  $focused · accessibilityFocused  $accessibilityFocused")
        }
}

@Serializable
data class FocusData(
    val width: Int,
    val height: Int,
    val attached: Boolean,
    val hasRoot: Boolean,
    val focus: FocusNode? = null,
    val history: List<FocusNode> = emptyList(),
    val nodes: List<FocusNode> = emptyList(),
    val truncated: Boolean = false,
    val marked: Boolean = false,
    val preview: Boolean = false,
) {
    val active get() = hasRoot && attached && focus?.onScreen(this) == true
}

data class FocusFinding(
    val index: Int,
    val issue: QaLabel,
)

object FocusScanner {
    fun scan(tree: FocusData): List<FocusFinding> {
        val nodes = tree.nodes
        val labels = nodes.map { it.label.isNotBlank() }.toMutableList()
        val focusable = nodes.map { it.focusable }.toMutableList()
        for (index in nodes.indices.reversed()) {
            val node = nodes[index]
            if (node.parent !in 0 until index || !node.visible) continue
            if (labels[index] && !node.clickable) labels[node.parent] = true
            if (focusable[index]) focusable[node.parent] = true
        }
        val siblings =
            nodes
                .filter { it.clickable && it.onScreen(tree) && it.label.isNotBlank() }
                .groupingBy { it.parent to it.label.trim().lowercase() }
                .eachCount()
        return buildList {
            nodes.forEachIndexed { index, node ->
                if (!node.onScreen(tree) || node.password || !node.enabled) return@forEachIndexed
                if ((node.clickable || node.checkable) && !labels[index]) add(FocusFinding(index, QaLabel.NoLabel))
                if (node.clickable && !focusable[index]) add(FocusFinding(index, QaLabel.KeyAccess))
                if (node.clickable &&
                    node.role.substringAfterLast('.') in setOf("", "View", "ViewGroup")
                ) {
                    add(FocusFinding(index, QaLabel.GenericRole))
                }
                if (!node.checkable && node.role.substringAfterLast('.') in setOf("Switch", "CheckBox", "RadioButton", "ToggleButton")) {
                    add(FocusFinding(index, QaLabel.NoState))
                }
                if (node.clickable && (siblings[node.parent to node.label.trim().lowercase()] ?: 0) > 1) {
                    add(FocusFinding(index, QaLabel.SameLabel))
                }
            }
        }
    }
}
