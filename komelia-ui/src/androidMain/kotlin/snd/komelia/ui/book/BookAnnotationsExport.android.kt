package snd.komelia.ui.book

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.RequiresApi
import androidx.core.graphics.withTranslation
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.context
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val savedToGallery = runCatching {
            savePngToMediaStoreGallery(suggestedFileName, pngBytes)
        }.getOrDefault(false)
        if (savedToGallery) return true
    }
    val target = FileKit.openFileSaver(
        suggestedName = suggestedFileName,
        extension = "png",
    ) ?: return false
    withContext(Dispatchers.IO) {
        target.write(pngBytes)
    }
    return true
}

@RequiresApi(Build.VERSION_CODES.Q)
private suspend fun savePngToMediaStoreGallery(
    suggestedFileName: String,
    pngBytes: ByteArray,
): Boolean = withContext(Dispatchers.IO) {
    val resolver = FileKit.context.contentResolver
    val cleanBase = suggestedFileName
        .trim()
        .removeSuffix(".png")
        .removeSuffix(".PNG")
        .replace(Regex("""[\\/:*?"<>|]+"""), "_")
        .ifBlank { "komelia-quote-card" }
    val displayName = "$cleanBase.png"
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Komelia")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values)
        ?: throw IOException("Failed to create MediaStore image entry")
    try {
        resolver.openOutputStream(uri)?.use { stream ->
            stream.write(pngBytes)
            stream.flush()
        } ?: throw IOException("Failed to open MediaStore output stream")

        val publishValues = ContentValues().apply {
            put(MediaStore.Images.Media.IS_PENDING, 0)
        }
        resolver.update(uri, publishValues, null, null)
        true
    } catch (error: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
}

actual fun renderBookQuoteCardPngBytes(
    quote: String,
    note: String,
    bookTitle: String,
    chapterTitle: String,
    accentHex: String,
): ByteArray? {
    val width = 1080
    val cardInset = 44f
    val paddingX = 96f
    val contentWidth = (width - paddingX * 2).toInt()
    val accentColor = parseAndroidHexColor(accentHex, Color.parseColor("#00638D"))

    val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#13283E")
        textSize = 42f
        typeface = Typeface.SERIF
    }
    val quoteLayout = StaticLayout.Builder
        .obtain(quote.trim().ifBlank { " " }, 0, quote.trim().ifBlank { " " }.length, quotePaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(14f, 1f)
        .setMaxLines(18)
        .build()

    val trimmedNote = note.trim()
    val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#52657A")
        textSize = 33f
        typeface = Typeface.SANS_SERIF
    }
    val noteLayout = if (trimmedNote.isNotEmpty()) {
        StaticLayout.Builder
            .obtain(trimmedNote, 0, trimmedNote.length, notePaint, contentWidth - 28)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1f)
            .setMaxLines(8)
            .build()
    } else null

    val quoteBlockTop = 216f
    val noteBlockHeight = if (noteLayout != null) 76f + noteLayout.height else 0f
    val footerHeight = 176f
    val height = (quoteBlockTop + quoteLayout.height + noteBlockHeight + footerHeight).toInt().coerceAtLeast(690)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.parseColor("#F1F5F9"))

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8E1EB")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    val cardRect = RectF(cardInset, cardInset, width - cardInset, height - cardInset)
    canvas.drawRoundRect(cardRect, 36f, 36f, cardPaint)
    canvas.drawRoundRect(cardRect, 36f, 36f, borderPaint)

    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    canvas.drawRoundRect(RectF(paddingX, 90f, paddingX + 52f, 96f), 3f, 3f, accentPaint)

    val quoteMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        textSize = 84f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    canvas.drawText("“", paddingX - 6f, 184f, quoteMarkPaint)

    canvas.withTranslation(paddingX, quoteBlockTop) {
        quoteLayout.draw(this)
    }

    if (noteLayout != null) {
        val dividerY = quoteBlockTop + quoteLayout.height + 34f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8E1EB")
            strokeWidth = 2f
        }
        canvas.drawLine(paddingX, dividerY, width - paddingX, dividerY, dividerPaint)

        val noteTop = dividerY + 34f
        canvas.drawRoundRect(
            RectF(paddingX, noteTop + 6f, paddingX + 6f, noteTop + noteLayout.height - 4f),
            3f,
            3f,
            accentPaint,
        )
        canvas.withTranslation(paddingX + 26f, noteTop) {
            noteLayout.draw(this)
        }
    }

    val footerDividerY = height - 156f
    val footerDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D8E1EB")
        strokeWidth = 1.5f
    }
    canvas.drawLine(paddingX, footerDividerY, width - paddingX, footerDividerY, footerDividerPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#13283E")
        textSize = 32f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    canvas.drawText(bookTitle.ifBlank { "Komelia" }.take(26), paddingX, height - 102f, titlePaint)

    val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#52657A")
        textSize = 26f
        typeface = Typeface.SANS_SERIF
    }
    if (chapterTitle.isNotBlank()) {
        canvas.drawText(chapterTitle.take(32), paddingX, height - 64f, subtitlePaint)
    }

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#52657A")
        textSize = 24f
        typeface = Typeface.SANS_SERIF
        textAlign = Paint.Align.RIGHT
    }
    canvas.drawText("Komelia Reader", width - paddingX, height - 102f, brandPaint)

    val output = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
    bitmap.recycle()
    return output.toByteArray()
}

private fun parseAndroidHexColor(hex: String, fallback: Int): Int = runCatching {
    val clean = hex.trim()
    if (clean.startsWith("#")) Color.parseColor(clean) else fallback
}.getOrDefault(fallback)
