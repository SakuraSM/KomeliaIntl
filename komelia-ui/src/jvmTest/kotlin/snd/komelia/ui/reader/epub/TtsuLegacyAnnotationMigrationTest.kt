package snd.komelia.ui.reader.epub

import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import snd.komelia.AppWindowState
import snd.komelia.fonts.UserFontsRepository
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.settings.EpubReaderSettingsRepository
import snd.komelia.settings.model.ChineseConversionMode
import snd.komelia.settings.model.EpubDisplaySettings
import snd.komelia.settings.model.EpubReaderType
import snd.komelia.settings.model.EpubTextAlign
import snd.komelia.settings.model.TtsuAnnotation
import snd.komelia.settings.model.TtsuReaderSettings
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.platform.PlatformType
import snd.komga.client.book.KomgaBookId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class InMemoryEpubSettingsRepository(
    initialTtsu: TtsuReaderSettings,
) : EpubReaderSettingsRepository {
    private val readerType = MutableStateFlow(EpubReaderType.TTSU_EPUB)
    private val komgaSettings = MutableStateFlow(buildJsonObject {})
    private val ttsuSettings = MutableStateFlow(initialTtsu)
    private val displaySettings = MutableStateFlow(EpubDisplaySettings())

    override fun getReaderType(): Flow<EpubReaderType> = readerType
    override suspend fun putReaderType(type: EpubReaderType) { readerType.value = type }
    override suspend fun getKomgaReaderSettings(): JsonObject = komgaSettings.value
    override suspend fun putKomgaReaderSettings(settings: JsonObject) { komgaSettings.value = settings }
    override suspend fun getTtsuReaderSettings(): TtsuReaderSettings = ttsuSettings.value
    override suspend fun putTtsuReaderSettings(settings: TtsuReaderSettings) { ttsuSettings.value = settings }
    override fun getDisplaySettings(): Flow<EpubDisplaySettings> = displaySettings
    override suspend fun putDisplaySettings(settings: EpubDisplaySettings) { displaySettings.value = settings }
}

private class FakeStudyWindowState : AppWindowState {
    override val isFullscreen = MutableStateFlow(false)
    override fun setFullscreen(enabled: Boolean, hideNavigationBar: Boolean) {}
    override fun copyTextToClipboard(text: String): Boolean = true
}

class TtsuLegacyAnnotationMigrationTest {

    @Test
    fun deletedAndEditedLegacyAnnotationsStayDeletedAndEditedAcrossReopenAndRestart() = runTest {
        val legacyDelete = TtsuAnnotation(
            id = "legacy-delete",
            bookId = "book-1",
            chapterReference = "OPS/ch1.xhtml",
            chapterIndex = 0,
            startCharacter = 10L,
            endCharacter = 25L,
            text = "应当被删除的旧版划线",
            color = "#facc15",
            createdAt = 100L,
            updatedAt = 100L,
        )
        val legacyEdit = TtsuAnnotation(
            id = "legacy-edit",
            bookId = "book-1",
            chapterReference = "OPS/ch2.xhtml#sec1",
            chapterIndex = 1,
            startCharacter = 120L,
            endCharacter = 140L,
            text = "应当保留并修改的旧版划线",
            color = "#facc15",
            createdAt = 200L,
            updatedAt = 200L,
        )
        val otherBookLegacy = TtsuAnnotation(
            id = "other-book-note",
            bookId = "book-2",
            chapterReference = "OPS/ch1.xhtml",
            chapterIndex = 0,
            startCharacter = 5L,
            endCharacter = 15L,
            text = "另一本书未打开的旧划线",
            color = "#4ade80",
            createdAt = 300L,
            updatedAt = 300L,
        )

        val settingsRepo = InMemoryEpubSettingsRepository(
            TtsuReaderSettings(
                annotationsByBook = mapOf(
                    "book-1" to listOf(legacyDelete, legacyEdit),
                    "book-2" to listOf(otherBookLegacy),
                )
            )
        )
        val annotationRepo = InMemoryReaderAnnotationRepository()

        fun newState(scope: CoroutineScope, scoped: Boolean = false): TtsuReaderState = TtsuReaderState(
            bookId = KomgaBookId("book-1"),
            book = null,
            bookApi = proxy { name, _ -> error("Unexpected book operation $name") },
            markReadProgress = true,
            serverUrl = MutableStateFlow(""),
            epubSettingsRepository = settingsRepo,
            displaySettings = MutableStateFlow(EpubDisplaySettings()),
            localeTag = "zh-CN",
            fontsRepository = proxy { name, _ -> error("Unexpected font operation $name") },
            windowState = FakeStudyWindowState(),
            platformType = PlatformType.MOBILE,
            coroutineScope = scope,
            bookSiblingsContext = BookSiblingsContext.Series,
            annotationRepository = if (scoped) snd.komelia.reader.AccountReaderAnnotationRepository(
                annotationRepo, snd.komelia.reader.readerAccountPrefix("https://one.invalid", "u"),
            ) else annotationRepo,
        )

        val scoped = newState(backgroundScope, scoped = true)
        val safeSettings = scoped.getReaderSettings()
        assertEquals(emptyMap(), safeSettings.annotationsByBook)
        scoped.putReaderSettings(safeSettings)
        assertEquals(2, settingsRepo.getTtsuReaderSettings().annotationsByBook.size)
        assertEquals(emptyList(), annotationRepo.getAll())

        fun newController(state: TtsuReaderState): EpubStudyController = EpubStudyController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "雾港诗选" },
            annotationRepository = annotationRepo,
            windowState = FakeStudyWindowState(),
            readTypographyState = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            applyTypographyPatch = {
                EpubTypographyState(0.6f, false, 0f, EpubTextAlign.START, ChineseConversionMode.NONE)
            },
            migrateLegacyAnnotations = state::migrateLegacyTtsuBookAnnotations,
        )

        // Session 1: open book -> migrate 2 legacy annotations & prune legacy key for book-1
        val state1 = newState(backgroundScope)
        val controller1 = newController(state1)
        val loadedSettings = state1.getReaderSettings()
        assertFalse("book-1" in loadedSettings.annotationsByBook)
        assertEquals(listOf("other-book-note"), loadedSettings.annotationsByBook["book-2"]?.map { it.id })

        val migrated = controller1.getBookAnnotations()
        assertEquals(listOf("legacy-delete", "legacy-edit"), migrated.map { it.id })

        // User deletes one migrated annotation and edits the other
        val afterDelete = controller1.deleteBookAnnotation(EpubAnnotationDeleteRequest(bookId = "book-1", id = "legacy-delete"))
        assertEquals(listOf("legacy-edit"), afterDelete.map { it.id })

        val afterEdit = controller1.upsertBookAnnotation(
            EpubAnnotationUpsertRequest(
                id = "legacy-edit",
                bookId = "book-1",
                chapterHref = "OPS/ch2.xhtml",
                chapterTitle = "第二章",
                quoteText = "应当保留并修改的旧版划线",
                noteText = "重开并重启后仍需保留的批注",
                color = "#60a5fa",
                style = "wavy",
                startCharacter = 120L,
                endCharacter = 140L,
            )
        )
        assertEquals(1, afterEdit.size)

        // Stale settings payload containing book-1 legacy annotations must not re-seed legacy storage
        state1.putReaderSettings(
            TtsuReaderSettings(
                fontSize = 24,
                annotationsByBook = mapOf("book-1" to listOf(legacyDelete, legacyEdit)),
            )
        )
        val persistedSettings = settingsRepo.getTtsuReaderSettings()
        assertEquals(24, persistedSettings.fontSize)
        assertFalse("book-1" in persistedSettings.annotationsByBook)
        assertEquals(listOf("other-book-note"), persistedSettings.annotationsByBook["book-2"]?.map { it.id })

        // Session 2 (new TtsuReaderState & EpubStudyController = reopen book / restart app)
        val state2 = newState(backgroundScope)
        val controller2 = newController(state2)
        state2.getReaderSettings()
        val reopenedAnnotations = controller2.getBookAnnotations()
        assertEquals(listOf("legacy-edit"), reopenedAnnotations.map { it.id })
        val edited = reopenedAnnotations.single()
        assertEquals("重开并重启后仍需保留的批注", edited.noteText)
        assertEquals("#60a5fa", edited.color)
        assertEquals(ReaderAnnotationStyle.WAVY, edited.style)

        // Book Details observer sees the exact same non-resurrected state
        val bookDetailsList = annotationRepo.observeByBook("book-1").first()
        assertEquals(listOf("legacy-edit"), bookDetailsList.map { it.id })
        assertEquals("重开并重启后仍需保留的批注", bookDetailsList.single().noteText)

        // Markdown export omits deleted highlight and keeps edited note
        val exported = controller2.exportBookAnnotationsMarkdown()
        assertEquals(1, exported.count)
        assertFalse(exported.markdown.contains("应当被删除的旧版划线"))
        assertTrue(exported.markdown.contains("应当保留并修改的旧版划线"))
        assertTrue(exported.markdown.contains("- 笔记：重开并重启后仍需保留的批注"))
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun <reified T> proxy(crossinline answer: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            answer(method.name, args.orEmpty())
        } as T
}
