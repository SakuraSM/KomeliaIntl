package snd.komelia.ui.book

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

actual suspend fun saveBookAnnotationsMarkdownFile(
    suggestedFileName: String,
    markdown: String,
): Boolean {
    val target = FileKit.openFileSaver(
        suggestedName = suggestedFileName,
        extension = "md",
    ) ?: return false
    withContext(Dispatchers.IO) {
        target.writeString(markdown)
    }
    return true
}

actual suspend fun saveBookQuoteCardPngFile(
    suggestedFileName: String,
    pngBytes: ByteArray,
): Boolean {
    if (pngBytes.isEmpty()) return false
    val target = FileKit.openFileSaver(
        suggestedName = suggestedFileName,
        extension = "png",
    ) ?: return false
    withContext(Dispatchers.IO) {
        target.write(pngBytes)
    }
    return true
}

actual fun renderBookQuoteCardPngBytes(
    quote: String,
    note: String,
    bookTitle: String,
    chapterTitle: String,
    accentHex: String,
): ByteArray? {
    val width = 1080
    val paddingX = 96
    val contentWidth = width - paddingX * 2
    val probe = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
    val probeG = probe.createGraphics()
    val quoteFont = Font(Font.SERIF, Font.PLAIN, 40)
    val noteFont = Font(Font.SANS_SERIF, Font.PLAIN, 30)

    probeG.font = quoteFont
    val quoteLines = wrapAwtLines(probeG.fontMetrics, quote, contentWidth).take(18)
    probeG.font = noteFont
    val noteLines = if (note.isNotBlank()) wrapAwtLines(probeG.fontMetrics, note.trim(), contentWidth - 28).take(8) else emptyList()
    probeG.dispose()

    val quoteHeight = quoteLines.size * 60
    val noteHeight = if (noteLines.isNotEmpty()) 84 + noteLines.size * 44 else 0
    val height = (260 + quoteHeight + noteHeight + 170).coerceAtLeast(690)

    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

    val bg = Color(0xF1, 0xF5, 0xF9)
    val ink = Color(0x13, 0x28, 0x3E)
    val muted = Color(0x52, 0x65, 0x7A)
    val border = Color(0xD8, 0xE1, 0xEB)
    val accent = parseAwtHexColor(accentHex, Color(0x00, 0x63, 0x8D))

    g.color = bg
    g.fillRect(0, 0, width, height)

    val cardShape = RoundRectangle2D.Float(44f, 44f, width - 88f, height - 88f, 36f, 36f)
    g.color = Color.WHITE
    g.fill(cardShape)
    g.color = border
    g.stroke = BasicStroke(3f)
    g.draw(cardShape)

    g.color = accent
    g.fill(RoundRectangle2D.Float(paddingX.toFloat(), 90f, 52f, 6f, 4f, 4f))
    g.font = Font(Font.SERIF, Font.BOLD, 80)
    g.drawString("“", paddingX - 4, 184)

    g.color = ink
    g.font = quoteFont
    var y = 246
    for (line in quoteLines) {
        g.drawString(line, paddingX, y)
        y += 60
    }

    if (noteLines.isNotEmpty()) {
        y += 18
        g.color = border
        g.stroke = BasicStroke(2f)
        g.drawLine(paddingX, y, width - paddingX, y)
        y += 48
        g.color = accent
        g.fillRect(paddingX, y - 24, 6, noteLines.size * 44 - 10)
        g.color = muted
        g.font = noteFont
        for (line in noteLines) {
            g.drawString(line, paddingX + 26, y)
            y += 44
        }
    }

    val footerY = height - 156
    g.color = border
    g.stroke = BasicStroke(1.5f)
    g.drawLine(paddingX, footerY, width - paddingX, footerY)

    g.color = ink
    g.font = Font(Font.SANS_SERIF, Font.BOLD, 30)
    g.drawString(bookTitle.ifBlank { "Komelia" }.take(26), paddingX, height - 102)

    if (chapterTitle.isNotBlank()) {
        g.color = muted
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 24)
        g.drawString(chapterTitle.take(32), paddingX, height - 66)
    }

    g.color = muted
    g.font = Font(Font.SANS_SERIF, Font.PLAIN, 22)
    val brand = "Komelia Reader"
    val brandWidth = g.fontMetrics.stringWidth(brand)
    g.drawString(brand, width - paddingX - brandWidth, height - 102)
    g.dispose()

    val out = ByteArrayOutputStream()
    ImageIO.write(image, "png", out)
    return out.toByteArray()
}

private fun wrapAwtLines(metrics: java.awt.FontMetrics, text: String, maxWidth: Int): List<String> {
    val lines = mutableListOf<String>()
    for (paragraph in text.split(Regex("""\r?\n"""))) {
        if (paragraph.isBlank()) {
            lines += ""
            continue
        }
        val current = StringBuilder()
        var index = 0
        while (index < paragraph.length) {
            val cp = paragraph.codePointAt(index)
            val charStr = String(Character.toChars(cp))
            val candidate = current.toString() + charStr
            if (metrics.stringWidth(candidate) > maxWidth && current.isNotEmpty()) {
                lines += current.toString()
                current.clear()
            }
            current.append(charStr)
            index += Character.charCount(cp)
        }
        if (current.isNotEmpty()) lines += current.toString()
    }
    return lines
}

private fun parseAwtHexColor(hex: String, fallback: Color): Color = runCatching {
    val clean = hex.trim().removePrefix("#")
    if (clean.length == 6) Color(clean.toInt(16)) else fallback
}.getOrDefault(fallback)
