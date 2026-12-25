package snd.komelia.ui.reader.epub

import kotlinx.serialization.Serializable
import snd.komelia.AppWindowState
import snd.komelia.image.PageShareService
import snd.komelia.image.SharedPageImage
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.formatAnnotationsAsMarkdown
import snd.komelia.reader.normalizeAnnotationChapterHref
import snd.komelia.settings.model.ChineseConversionMode
import snd.komelia.settings.model.EpubTextAlign
import snd.komelia.ui.book.saveBookQuoteCardPngFile
import snd.webview.KomeliaWebview
import kotlin.io.encoding.Base64
import kotlin.time.Clock

@Serializable
data class EpubTypographyState(
    val paragraphSpacingEm: Float,
    val firstLineIndent: Boolean,
    val letterSpacingEm: Float,
    val textAlign: EpubTextAlign,
    val chineseConversion: ChineseConversionMode,
)

@Serializable
data class EpubTypographyPatch(
    val paragraphSpacingEm: Float? = null,
    val firstLineIndent: Boolean? = null,
    val letterSpacingEm: Float? = null,
    val textAlign: EpubTextAlign? = null,
    val chineseConversion: ChineseConversionMode? = null,
)

@Serializable
data class EpubAnnotationUpsertRequest(
    val id: String,
    val bookId: String = "",
    val chapterHref: String,
    val chapterTitle: String = "",
    val quoteText: String,
    val noteText: String = "",
    val color: String = DEFAULT_ANNOTATION_COLOR,
    val style: String = ReaderAnnotationStyle.HIGHLIGHT.wireValue,
    val startCharacter: Long = 0L,
    val endCharacter: Long = 0L,
    val locatorJson: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class EpubAnnotationDeleteRequest(
    val bookId: String = "",
    val id: String,
)

@Serializable
data class EpubAnnotationsMarkdownExport(
    val markdown: String,
    val count: Int,
    val copiedToClipboard: Boolean,
)

@Serializable
data class EpubShareImageRequest(
    val dataUrl: String,
    val fileName: String = "komelia-quote-card.png",
)

private val PNG_MAGIC_HEADER = byteArrayOf(
    0x89.toByte(),
    0x50,
    0x4E,
    0x47,
    0x0D,
    0x0A,
    0x1A,
    0x0A,
)

internal fun decodePngDataUrl(dataUrl: String): ByteArray? {
    val trimmed = dataUrl.trim()
    if (trimmed.isEmpty()) return null
    val base64Payload = when {
        trimmed.startsWith("data:image/png;base64,", ignoreCase = true) ->
            trimmed.substringAfter(',')
        !trimmed.startsWith("data:", ignoreCase = true) -> trimmed
        else -> return null
    }
    if (base64Payload.isBlank()) return null
    val bytes = runCatching { Base64.decode(base64Payload) }.getOrNull() ?: return null
    if (bytes.size <= PNG_MAGIC_HEADER.size) return null
    for (i in PNG_MAGIC_HEADER.indices) {
        if (bytes[i] != PNG_MAGIC_HEADER[i]) return null
    }
    return bytes
}

private fun sanitizeQuoteCardBaseName(fileName: String): String {
    val base = fileName.trim().removeSuffix(".png").removeSuffix(".PNG")
        .replace(Regex("""[\\/:*?"<>|]+"""), "_")
        .trim()
    return base.ifBlank { "komelia-quote-card" }
}

internal class EpubStudyController(
    private val bookIdProvider: () -> String,
    private val bookTitleProvider: () -> String,
    annotationRepository: ReaderAnnotationRepository,
    private val windowState: AppWindowState,
    private val readTypographyState: () -> EpubTypographyState,
    private val applyTypographyPatch: suspend (EpubTypographyPatch) -> EpubTypographyState,
    private val migrateLegacyAnnotations: suspend (String) -> Unit = {},
    private val pageShareService: PageShareService? = null,
    private val saveQuoteCardPng: suspend (String, ByteArray) -> Boolean = ::saveBookQuoteCardPngFile,
    private val consumeInitialAnnotationId: () -> String? = { null },
    private val incognito: Boolean = false,
) {
    private val effectiveRepository: ReaderAnnotationRepository =
        if (incognito) InMemoryReaderAnnotationRepository() else annotationRepository
    private var migratedBookId: String? = null

    fun consumeInitialAnnotationId(): String? = consumeInitialAnnotationId.invoke()

    suspend fun getBookAnnotations(): List<ReaderAnnotation> {
        val currentBookId = bookIdProvider()
        if (currentBookId.isBlank()) return emptyList()
        if (!incognito && migratedBookId != currentBookId) {
            migrateLegacyAnnotations(currentBookId)
            migratedBookId = currentBookId
        }
        return effectiveRepository.getByBook(currentBookId)
    }

    suspend fun upsertBookAnnotation(request: EpubAnnotationUpsertRequest): List<ReaderAnnotation> {
        val currentBookId = request.bookId.ifBlank { bookIdProvider() }
        val now = Clock.System.now().toEpochMilliseconds()
        val existing = effectiveRepository.getByBook(currentBookId).firstOrNull { it.id == request.id }
        val annotation = ReaderAnnotation(
            id = request.id,
            bookId = currentBookId,
            chapterHref = normalizeAnnotationChapterHref(request.chapterHref),
            chapterTitle = request.chapterTitle,
            quoteText = request.quoteText,
            noteText = request.noteText,
            color = request.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
            style = ReaderAnnotationStyle.fromWireValue(request.style),
            startCharacter = request.startCharacter,
            endCharacter = request.endCharacter,
            locatorJson = request.locatorJson,
            createdAt = existing?.createdAt ?: request.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = request.updatedAt.takeIf { it > 0L } ?: now,
            bookTitle = existing?.bookTitle?.ifBlank { bookTitleProvider() } ?: bookTitleProvider(),
        )
        effectiveRepository.upsert(annotation)
        return effectiveRepository.getByBook(currentBookId)
    }

    suspend fun deleteBookAnnotation(request: EpubAnnotationDeleteRequest): List<ReaderAnnotation> {
        val currentBookId = request.bookId.ifBlank { bookIdProvider() }
        effectiveRepository.delete(currentBookId, request.id)
        return effectiveRepository.getByBook(currentBookId)
    }

    suspend fun exportBookAnnotationsMarkdown(): EpubAnnotationsMarkdownExport {
        val annotations = getBookAnnotations()
        val markdown = formatAnnotationsAsMarkdown(
            bookTitle = bookTitleProvider(),
            annotations = annotations,
        )
        val copied = windowState.copyTextToClipboard(markdown)
        return EpubAnnotationsMarkdownExport(
            markdown = markdown,
            count = annotations.size,
            copiedToClipboard = copied,
        )
    }

    fun copyText(text: String): Boolean {
        if (text.isEmpty()) return false
        return windowState.copyTextToClipboard(text)
    }

    fun getTypographyState(): EpubTypographyState = readTypographyState()

    suspend fun updateTypographyState(patch: EpubTypographyPatch): EpubTypographyState {
        return applyTypographyPatch(patch)
    }

    suspend fun shareReaderImage(request: EpubShareImageRequest): Boolean {
        val service = pageShareService ?: return false
        val bytes = decodePngDataUrl(request.dataUrl) ?: return false
        service.share(SharedPageImage(encodedImage = bytes, pageNumber = 1))
        return true
    }

    suspend fun saveReaderImage(request: EpubShareImageRequest): Boolean {
        val bytes = decodePngDataUrl(request.dataUrl) ?: return false
        return saveQuoteCardPng(sanitizeQuoteCardBaseName(request.fileName), bytes)
    }
}

suspend fun bindEpubStudyBridge(
    webview: KomeliaWebview,
    bookIdProvider: () -> String,
    bookTitleProvider: () -> String,
    annotationRepository: ReaderAnnotationRepository,
    windowState: AppWindowState,
    readTypographyState: () -> EpubTypographyState,
    applyTypographyPatch: suspend (EpubTypographyPatch) -> EpubTypographyState,
    migrateLegacyAnnotations: suspend (String) -> Unit = {},
    pageShareService: PageShareService? = null,
    saveQuoteCardPng: suspend (String, ByteArray) -> Boolean = ::saveBookQuoteCardPngFile,
    consumeInitialAnnotationId: () -> String? = { null },
    incognito: Boolean = false,
) {
    val controller = EpubStudyController(
        bookIdProvider = bookIdProvider,
        bookTitleProvider = bookTitleProvider,
        annotationRepository = annotationRepository,
        windowState = windowState,
        readTypographyState = readTypographyState,
        applyTypographyPatch = applyTypographyPatch,
        migrateLegacyAnnotations = migrateLegacyAnnotations,
        pageShareService = pageShareService,
        saveQuoteCardPng = saveQuoteCardPng,
        consumeInitialAnnotationId = consumeInitialAnnotationId,
        incognito = incognito,
    )
    webview.bind<Unit, List<ReaderAnnotation>>("getBookAnnotations") {
        controller.getBookAnnotations()
    }
    webview.bind<Unit, String?>("consumeInitialAnnotationId") {
        controller.consumeInitialAnnotationId()
    }
    webview.bind<EpubAnnotationUpsertRequest, List<ReaderAnnotation>>("upsertBookAnnotation") { request ->
        controller.upsertBookAnnotation(request)
    }
    webview.bind<EpubAnnotationDeleteRequest, List<ReaderAnnotation>>("deleteBookAnnotation") { request ->
        controller.deleteBookAnnotation(request)
    }
    webview.bind<Unit, EpubAnnotationsMarkdownExport>("exportBookAnnotationsMarkdown") {
        controller.exportBookAnnotationsMarkdown()
    }
    webview.bind<String, Boolean>("copyReaderText") { text ->
        controller.copyText(text)
    }
    webview.bind<Unit, EpubTypographyState>("getEpubTypographySettings") {
        controller.getTypographyState()
    }
    webview.bind<EpubTypographyPatch, EpubTypographyState>("updateEpubTypographySettings") { patch ->
        controller.updateTypographyState(patch)
    }
    webview.bind<EpubShareImageRequest, Boolean>("shareReaderImage") { request ->
        controller.shareReaderImage(request)
    }
    webview.bind<EpubShareImageRequest, Boolean>("saveReaderImage") { request ->
        controller.saveReaderImage(request)
    }
}
