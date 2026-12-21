package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.command.FocusScanner
import kotlinx.serialization.json.Json
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO

internal object FocusEvidence {
    fun append(
        zip: ZipOutputStream,
        screenshot: File,
        data: FocusData,
    ) {
        val focus = checkNotNull(data.focus)
        check(data.active && !data.preview && data.nodes.isNotEmpty())

        fun text(
            name: String,
            value: String,
        ) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(value.toByteArray())
        }
        val findings = FocusScanner.scan(data)
        text(
            "hierarchy.json",
            Json {
                prettyPrint = true
                encodeDefaults = true
            }.encodeToString(FocusData.serializer(), data),
        )
        text("focus.txt", focus.details())
        text(
            "history.txt",
            data.history.joinToString("\n\n") { "#${it.sequence}  ${java.time.Instant.ofEpochMilli(it.time)}\n${it.details()}" },
        )
        text(
            "review.txt",
            buildString {
                appendLine("Manual review candidates · ${findings.size}")
                appendLine("Nodes · ${data.nodes.size} · truncated=${data.truncated}")
                for (item in findings) {
                    val n = data.nodes[item.index]
                    appendLine("#${item.index}  ${item.issue.english}  ${n.title}  ${n.bounds}")
                }
            },
        )
        val image = checkNotNull(ImageIO.read(screenshot))
        val sx = image.width.toDouble() / data.width
        val sy = image.height.toDouble() / data.height
        val g = image.createGraphics()
        try {
            g.scale(sx, sy)
            val x = focus.left.coerceIn(0, data.width)
            val y = focus.top.coerceIn(0, data.height)
            val w = focus.right.coerceAtMost(data.width) - x
            val h = focus.bottom.coerceAtMost(data.height) - y
            val unit = (minOf(data.width, data.height) / 180).coerceAtLeast(3)
            g.stroke = BasicStroke(unit * 1.8f)
            g.color = Color.BLACK
            g.drawRect(x, y, w, h)
            g.stroke = BasicStroke(unit.toFloat())
            g.color = Color(0x76FF03)
            g.drawRect(x, y, w, h)
            val label = "#${focus.sequence}  ${focus.title.take(55)}  ${focus.bounds}"
            g.font = Font("Dialog", Font.BOLD, unit * 4)
            val box = (g.fontMetrics.stringWidth(label) + unit * 4).coerceAtMost(data.width)
            val tx = x.coerceAtMost(data.width - box)
            val ty = if (y > unit * 10) y - unit * 10 else (y + h + unit * 2).coerceAtMost(data.height - unit * 8)
            g.color = Color.BLACK
            g.fillRect(tx, ty, box, unit * 8)
            g.color = Color.WHITE
            g.drawString(label, tx + unit * 2, ty + unit * 5)
        } finally {
            g.dispose()
        }
        zip.putNextEntry(ZipEntry("annotated.png"))
        check(ImageIO.write(image, "png", zip))
    }
}
