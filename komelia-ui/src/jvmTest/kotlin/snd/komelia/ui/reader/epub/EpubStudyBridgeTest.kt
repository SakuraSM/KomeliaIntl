package snd.komelia.ui.reader.epub

import kotlinx.coroutines.test.runTest
import snd.komelia.AppWindowState
import snd.komelia.image.PageShareService
import snd.komelia.image.SharedPageImage
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.settings.model.ChineseConversionMode
import snd.komelia.settings.model.EpubTextAlign
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class RecordingClipboardWindowState : AppWindowState {
    override val isFullscreen = kotlinx.coroutines.flow.flowOf(false)
    val copiedTexts = mutableListOf<String>()

    override fun setFullscreen(enabled: Boolean, hideNavigationBar: Boolean) {}

    override fun copyTextToClipboard(text: String): Boolean {
        copiedTexts += text
        return true
    }
}

class EpubStudyBridgeTest {

    @Test
    fun typographyPatchClampsRangesAndPreservesUnspecifiedFields() = runTest {
        var state = EpubTypographyState(
            paragraphSpacingEm = 0.6f,
            firstLineIndent = false,
            letterSpacingEm = 0f,
            textAlign = EpubTextAlign.START,
            chineseConversion = ChineseConversionMode.NONE,
        )
        val controller = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "星轨之海" },
            annotationRepository = InMemoryReaderAnnotationRepository(),
            windowState = RecordingClipboardWindowState(),
            readTypographyState = { state },
            applyTypographyPatch = { patch ->
                state = state.copy(
                    paragraphSpacingEm = (patch.paragraphSpacingEm ?: state.paragraphSpacingEm).coerceIn(0f, 2f),
                    firstLineIndent = patch.firstLineIndent ?: state.firstLineIndent,
                    letterSpacingEm = (patch.letterSpacingEm ?: state.letterSpacingEm).coerceIn(0f, 0.25f),
                    textAlign = patch.textAlign ?: state.textAlign,
                    chineseConversion = patch.chineseConversion ?: state.chineseConversion,
                )
                state
            },
        )

        val updated = controller.updateTypographyState(
            EpubTypographyPatch(
                paragraphSpacingEm = 5.0f,
                firstLineIndent = true,
                letterSpacingEm = 0.9f,
                textAlign = EpubTextAlign.JUSTIFY,
                chineseConversion = ChineseConversionMode.TO_TRADITIONAL,
            )
        )

        assertEquals(2.0f, updated.paragraphSpacingEm)
        assertTrue(updated.firstLineIndent)
        assertEquals(0.25f, updated.letterSpacingEm)
        assertEquals(EpubTextAlign.JUSTIFY, updated.textAlign)
        assertEquals(ChineseConversionMode.TO_TRADITIONAL, updated.chineseConversion)
    }

    @Test
    fun annotationCrudAndMarkdownExportWorkAcrossNormalizedChapterHrefs() = runTest {
        val repo = InMemoryReaderAnnotationRepository()
        val windowState = RecordingClipboardWindowState()
        var migrated = false
        val controller = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "星轨之海" },
            annotationRepository = repo,
            windowState = windowState,
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            migrateLegacyAnnotations = { targetBookId ->
                if (!migrated) {
                    migrated = true
                    repo.upsert(
                        ReaderAnnotation(
                            id = "legacy-1",
                            bookId = targetBookId,
                            chapterHref = "OEBPS/ch0.xhtml",
                            quoteText = "序章旧划线",
                            createdAt = 10L,
                            updatedAt = 10L,
                        )
                    )
                }
            },
        )

        val initial = controller.getBookAnnotations()
        assertEquals(listOf("legacy-1"), initial.map { it.id })

        val afterUpsert = controller.upsertBookAnnotation(
            EpubAnnotationUpsertRequest(
                id = "new-1",
                chapterHref = "http://127.0.0.1:25600/api/v1/books/book-1/resource/OEBPS/ch1.xhtml#p2",
                chapterTitle = "第一章",
                quoteText = "海面上亮起航标灯",
                noteText = "双引擎共享批注",
                color = "#60a5fa",
                style = "underline",
                startCharacter = 200L,
                endCharacter = 208L,
            )
        )
        assertEquals(2, afterUpsert.size)
        val created = afterUpsert.first { it.id == "new-1" }
        assertEquals("OEBPS/ch1.xhtml", created.chapterHref)
        assertEquals(ReaderAnnotationStyle.UNDERLINE, created.style)

        val export = controller.exportBookAnnotationsMarkdown()
        assertEquals(2, export.count)
        assertTrue(export.copiedToClipboard)
        assertTrue(export.markdown.contains("# 星轨之海"))
        assertTrue(export.markdown.contains("> 海面上亮起航标灯"))
        assertTrue(export.markdown.contains("- 笔记：双引擎共享批注"))
        assertEquals(listOf(export.markdown), windowState.copiedTexts)

        val afterDelete = controller.deleteBookAnnotation(EpubAnnotationDeleteRequest(id = "legacy-1"))
        assertEquals(listOf("new-1"), afterDelete.map { it.id })
    }

    @Test
    fun shareAndSaveReaderImageDecodePngAndInvokeNativeHandlers() = runTest {
        val samplePng = byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
            0x00,
            0x01,
            0x02,
            0x03,
        )
        val validDataUrl = "data:image/png;base64,${Base64.encode(samplePng)}"
        val sharedImages = mutableListOf<SharedPageImage>()
        val savedFiles = mutableListOf<Pair<String, ByteArray>>()
        val controller = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "雾港诗选" },
            annotationRepository = InMemoryReaderAnnotationRepository(),
            windowState = RecordingClipboardWindowState(),
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            pageShareService = PageShareService { sharedImages += it },
            saveQuoteCardPng = { baseName, bytes ->
                savedFiles += baseName to bytes
                true
            },
        )

        assertContentEquals(samplePng, decodePngDataUrl(validDataUrl))
        assertNull(decodePngDataUrl("data:image/jpeg;base64,AAAA"))
        assertNull(decodePngDataUrl("data:image/png;base64,not-a-png"))

        assertTrue(
            controller.shareReaderImage(
                EpubShareImageRequest(dataUrl = validDataUrl, fileName = "雾港/诗选.png")
            )
        )
        assertEquals(1, sharedImages.size)
        assertEquals(1, sharedImages.single().pageNumber)
        assertContentEquals(samplePng, sharedImages.single().encodedImage)

        assertTrue(
            controller.saveReaderImage(
                EpubShareImageRequest(dataUrl = validDataUrl, fileName = "雾港:诗选.png")
            )
        )
        assertEquals("雾港_诗选", savedFiles.single().first)
        assertContentEquals(samplePng, savedFiles.single().second)

        assertFalse(controller.shareReaderImage(EpubShareImageRequest(dataUrl = "data:image/jpeg;base64,AAAA")))
        assertFalse(controller.saveReaderImage(EpubShareImageRequest(dataUrl = "")))

        assertTrue(
            controller.saveReaderImage(
                EpubShareImageRequest(dataUrl = validDataUrl, fileName = "   .PNG ")
            )
        )
        assertEquals("komelia-quote-card", savedFiles.last().first)

        val failingController = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "雾港诗选" },
            annotationRepository = InMemoryReaderAnnotationRepository(),
            windowState = RecordingClipboardWindowState(),
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            saveQuoteCardPng = { _, _ -> throw IllegalStateException("MediaStore unavailable") },
        )
        assertFailsWith<IllegalStateException> {
            failingController.saveReaderImage(
                EpubShareImageRequest(dataUrl = validDataUrl, fileName = "quote.png")
            )
        }
    }

    @Test
    fun consumeInitialAnnotationIdYieldsOnceWithoutBreakingAnnotationQueries() = runTest {
        var pending: String? = "note-42"
        val controller = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "雾港诗选" },
            annotationRepository = InMemoryReaderAnnotationRepository(),
            windowState = RecordingClipboardWindowState(),
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            consumeInitialAnnotationId = { pending.also { pending = null } },
        )

        assertEquals("note-42", controller.consumeInitialAnnotationId())
        assertNull(controller.consumeInitialAnnotationId())
    }

    @Test
    fun incognitoStudyControllerNeverMutatesPersistentRepositoryOrRunsMigration() = runTest {
        val persistentRepo = InMemoryReaderAnnotationRepository(
            listOf(
                ReaderAnnotation(
                    id = "existing-1",
                    bookId = "book-1",
                    chapterHref = "ch1.xhtml",
                    quoteText = "持久化划线",
                    createdAt = 10L,
                    updatedAt = 10L,
                )
            )
        )
        var migrationCalls = 0
        val controller = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "雾港诗选" },
            annotationRepository = persistentRepo,
            windowState = RecordingClipboardWindowState(),
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            migrateLegacyAnnotations = { migrationCalls += 1 },
            incognito = true,
        )

        assertTrue(controller.getBookAnnotations().isEmpty())
        assertEquals(0, migrationCalls)

        val localAfterUpsert = controller.upsertBookAnnotation(
            EpubAnnotationUpsertRequest(
                id = "incognito-note",
                chapterHref = "ch1.xhtml",
                quoteText = "无痕临时划线",
                noteText = "仅本次阅读",
            )
        )
        assertEquals(listOf("incognito-note"), localAfterUpsert.map { it.id })
        assertEquals(listOf("existing-1"), persistentRepo.getByBook("book-1").map { it.id })

        val localAfterDelete = controller.deleteBookAnnotation(EpubAnnotationDeleteRequest(id = "incognito-note"))
        assertTrue(localAfterDelete.isEmpty())
        assertEquals(listOf("existing-1"), persistentRepo.getByBook("book-1").map { it.id })
        assertEquals(0, migrationCalls)
    }
}
