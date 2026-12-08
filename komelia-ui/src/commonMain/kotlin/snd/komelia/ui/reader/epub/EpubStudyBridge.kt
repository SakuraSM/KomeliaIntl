package snd.komelia.ui.reader.epub

import kotlinx.serialization.Serializable
import snd.komelia.AppWindowState
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.formatAnnotationsAsMarkdown
import snd.komelia.reader.normalizeAnnotationChapterHref
import snd.komelia.settings.model.ChineseConversionMode
import snd.komelia.settings.model.EpubTextAlign
import snd.webview.KomeliaWebview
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

internal class EpubStudyController(
    private val bookIdProvider: () -> String,
    private val bookTitleProvider: () -> String,
    private val annotationRepository: ReaderAnnotationRepository,
    private val windowState: AppWindowState,
    private val readTypographyState: () -> EpubTypographyState,
    private val applyTypographyPatch: suspend (EpubTypographyPatch) -> EpubTypographyState,
    private val migrateLegacyAnnotations: suspend (String) -> Unit = {},
) {
    private var migratedBookId: String? = null

    suspend fun getBookAnnotations(): List<ReaderAnnotation> {
        val currentBookId = bookIdProvider()
        if (currentBookId.isBlank()) return emptyList()
        if (migratedBookId != currentBookId) {
            migratedBookId = currentBookId
            migrateLegacyAnnotations(currentBookId)
        }
        return annotationRepository.getByBook(currentBookId)
    }

    suspend fun upsertBookAnnotation(request: EpubAnnotationUpsertRequest): List<ReaderAnnotation> {
        val currentBookId = request.bookId.ifBlank { bookIdProvider() }
        val now = Clock.System.now().toEpochMilliseconds()
        val existing = annotationRepository.getByBook(currentBookId).firstOrNull { it.id == request.id }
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
        )
        annotationRepository.upsert(annotation)
        return annotationRepository.getByBook(currentBookId)
    }

    suspend fun deleteBookAnnotation(request: EpubAnnotationDeleteRequest): List<ReaderAnnotation> {
        val currentBookId = request.bookId.ifBlank { bookIdProvider() }
        annotationRepository.delete(currentBookId, request.id)
        return annotationRepository.getByBook(currentBookId)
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
) {
    val controller = EpubStudyController(
        bookIdProvider = bookIdProvider,
        bookTitleProvider = bookTitleProvider,
        annotationRepository = annotationRepository,
        windowState = windowState,
        readTypographyState = readTypographyState,
        applyTypographyPatch = applyTypographyPatch,
        migrateLegacyAnnotations = migrateLegacyAnnotations,
    )
    webview.bind<Unit, List<ReaderAnnotation>>("getBookAnnotations") {
        controller.getBookAnnotations()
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
}
