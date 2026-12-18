package snd.komelia.ui.reader.epub

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toLocalDateTime
import snd.komelia.settings.model.EpubReaderType
import androidx.compose.ui.graphics.Color
import io.github.oshai.kotlinlogging.KotlinLogging
import snd.komelia.settings.model.EpubDisplaySettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import snd.komelia.AppWindowState
import snd.komelia.fonts.UserFontsRepository
import snd.komelia.image.PageShareService
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.komga.api.KomgaReadListApi
import snd.komelia.komga.api.KomgaSeriesApi
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.InMemoryReadingStatsRepository
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingStatsRepository
import snd.komelia.reader.defaultTimezoneAndOffset
import snd.komelia.settings.EpubReaderSettingsRepository
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.model.EpubReaderType.KOMGA_EPUB
import snd.komelia.settings.model.EpubReaderType.TTSU_EPUB
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LoadState
import snd.komelia.ui.explicitLocaleTag
import snd.komelia.ui.platform.PlatformType
import snd.komga.client.book.KomgaBookId
import snd.webview.KomeliaWebview
import kotlin.time.Clock
import kotlin.time.Instant

private val logger = KotlinLogging.logger {}

class EpubReaderViewModel(
    private val bookId: KomgaBookId,
    private val book: KomeliaBook?,
    private val markReadProgress: Boolean,
    private val bookApi: KomgaBookApi,
    private val seriesApi: KomgaSeriesApi,
    private val readListApi: KomgaReadListApi,
    private val serverUrl: StateFlow<String>,
    private val epubSettingsRepository: EpubReaderSettingsRepository,
    private val settingsRepository: CommonSettingsRepository,
    private val fontsRepository: UserFontsRepository,
    private val windowState: AppWindowState,
    private val platformType: PlatformType,
    private val bookSiblingsContext: BookSiblingsContext,
    private val readerAnnotationRepository: ReaderAnnotationRepository = InMemoryReaderAnnotationRepository(),
    private val readerBookmarkRepository: ReaderBookmarkRepository = InMemoryReaderBookmarkRepository(),
    private val readingStatsRepository: ReadingStatsRepository = InMemoryReadingStatsRepository(),
    private val pageShareService: PageShareService? = null,
) : StateScreenModel<LoadState<EpubReaderState>>(LoadState.Uninitialized) {

    val displaySettings = MutableStateFlow(EpubDisplaySettings())
    val chromeAppearance = MutableStateFlow(EpubChromeAppearance())
    val readerKeepScreenOn = MutableStateFlow(false)
    val readerScreenBrightness = MutableStateFlow<Float?>(null)
    val readerStatusBarEnabled = MutableStateFlow(true)
    val userActivityFlow = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val retainedReader = RetainedEpubReader()
    private var openingBookId = bookId
    private var openingChapter: String? = null
    private var openingAnnotationId: String? = null

    override fun onDispose() {
        retainedReader.dispose()
        super.onDispose()
    }

    suspend fun initialize(
        navigator: Navigator,
        initialChapterHref: String? = null,
        initialAnnotationId: String? = null,
    ) {
        if (state.value is LoadState.Loading) return
        val replace = initialChapterHref != null || initialAnnotationId != null
        openReader(navigator, bookId, initialChapterHref, initialAnnotationId, replaceExisting = replace)
    }

    suspend fun retry(navigator: Navigator) {
        if (state.value is LoadState.Loading) return
        val previous = (state.value as? LoadState.Success)?.value as? KomgaEpubReaderState
        val retryBookId = previous?.bookId?.value ?: openingBookId
        val retryChapter = previous?.failedChapter ?: openingChapter.takeIf { retryBookId == openingBookId }
        val retryAnnotationId = openingAnnotationId.takeIf { retryBookId == openingBookId }
        openReader(navigator, retryBookId, retryChapter, retryAnnotationId, replaceExisting = true)
    }

    private suspend fun openReader(
        navigator: Navigator,
        targetBookId: KomgaBookId,
        chapterHref: String?,
        annotationId: String?,
        replaceExisting: Boolean,
    ) {
        if (replaceExisting || state.value !is LoadState.Success) {
            openingBookId = targetBookId
            openingChapter = chapterHref
            openingAnnotationId = annotationId
            mutableState.value = LoadState.Loading
        }
        try {
            displaySettings.value = epubSettingsRepository.getDisplaySettings().first()
            readerKeepScreenOn.value = settingsRepository.getReaderKeepScreenOn().first()
            readerScreenBrightness.value = settingsRepository.getReaderScreenBrightness().first()
            readerStatusBarEnabled.value = settingsRepository.getReaderStatusBarEnabled().first()
            val selectedType = epubSettingsRepository.getReaderType().first()
            val reader = retainedReader.select(selectedType, replaceExisting) {
                createReader(selectedType, targetBookId, chapterHref, annotationId)
            }
            reader.initialize(navigator)
            mutableState.value = when (val result = reader.state.value) {
                is LoadState.Error -> LoadState.Error(result.exception)
                is LoadState.Success -> LoadState.Success(reader)
                LoadState.Loading, LoadState.Uninitialized -> error("EPUB reader did not initialize")
            }
        } catch (cancelled: CancellationException) {
            mutableState.value = LoadState.Uninitialized
            throw cancelled
        } catch (error: Exception) {
            logger.catching(error)
            mutableState.value = LoadState.Error(error)
        }
    }

    private suspend fun createReader(
        type: EpubReaderType,
        targetBookId: KomgaBookId,
        initialChapterHref: String?,
        initialAnnotationId: String?,
    ): EpubReaderState {
        var pendingChapter = initialChapterHref
        var pendingNativeAnnotationId = initialAnnotationId
        var pendingFocusAnnotationId = initialAnnotationId
        val consumeInitialChapter = { pendingChapter.also { pendingChapter = null } }
        val consumeInitialAnnotationId = { pendingNativeAnnotationId.also { pendingNativeAnnotationId = null } }
        val consumeFocusAnnotationId = { pendingFocusAnnotationId.also { pendingFocusAnnotationId = null } }
        return when (type) {
        KOMGA_EPUB -> KomgaEpubReaderState(
            bookId = targetBookId,
            book = book?.takeIf { it.id == targetBookId },
            bookApi = bookApi,
            seriesApi = seriesApi,
            readListApi = readListApi,
            serverUrl = serverUrl,
            markReadProgress = markReadProgress,
            epubSettingsRepository = epubSettingsRepository,
            displaySettings = displaySettings,
            chromeAppearance = chromeAppearance,
            windowState = windowState,
            platformType = platformType,
            coroutineScope = screenModelScope,
            bookSiblingsContext = bookSiblingsContext,
            consumeInitialChapter = consumeInitialChapter,
            consumeInitialAnnotationId = consumeInitialAnnotationId,
            consumeFocusAnnotationId = consumeFocusAnnotationId,
            readImmersionState = ::readImmersionState,
            applyImmersionPatch = ::applyImmersionPatch,
            annotationRepository = readerAnnotationRepository,
            bookmarkRepository = readerBookmarkRepository,
            readTypographyState = ::readTypographyState,
            applyTypographyPatch = ::applyTypographyPatch,
            pageShareService = pageShareService,
            onUserActivity = { userActivityFlow.tryEmit(Unit) },
        )
        TTSU_EPUB -> TtsuReaderState(
            bookId = targetBookId,
            book = book?.takeIf { it.id == targetBookId },
            bookApi = bookApi,
            markReadProgress = markReadProgress,
            serverUrl = serverUrl,
            epubSettingsRepository = epubSettingsRepository,
            displaySettings = displaySettings,
            chromeAppearance = chromeAppearance,
            localeTag = settingsRepository.getAppLanguage().first().explicitLocaleTag(),
            fontsRepository = fontsRepository,
            windowState = windowState,
            platformType = platformType,
            coroutineScope = screenModelScope,
            bookSiblingsContext = bookSiblingsContext,
            consumeInitialChapter = consumeInitialChapter,
            consumeInitialAnnotationId = consumeInitialAnnotationId,
            consumeFocusAnnotationId = consumeFocusAnnotationId,
            readImmersionState = ::readImmersionState,
            applyImmersionPatch = ::applyImmersionPatch,
            annotationRepository = readerAnnotationRepository,
            bookmarkRepository = readerBookmarkRepository,
            readTypographyState = ::readTypographyState,
            applyTypographyPatch = ::applyTypographyPatch,
            pageShareService = pageShareService,
            onUserActivity = { userActivityFlow.tryEmit(Unit) },
            onBookCompleted = { completedBookId, completedTitle ->
                if (markReadProgress) {
                    withContext(NonCancellable) {
                        val nowWall = Clock.System.now().toEpochMilliseconds()
                        val (_, offsetMin) = defaultTimezoneAndOffset(nowWall)
                        val zone = FixedOffsetTimeZone(UtcOffset(minutes = offsetMin.coerceIn(-18 * 60, 18 * 60)))
                        val localDate = Instant.fromEpochMilliseconds(nowWall).toLocalDateTime(zone).date.toString()
                        runCatching {
                            readingStatsRepository.upsertCompletion(
                                ReadingCompletionRecord(
                                    id = "completion:$completedBookId:epub_reader",
                                    bookId = completedBookId,
                                    bookTitle = completedTitle,
                                    completedAt = nowWall,
                                    localDate = localDate,
                                    source = "epub_reader",
                                    updatedAt = nowWall,
                                    deletedAt = null,
                                    syncVersion = 1L,
                                )
                            )
                        }
                    }
                }
            },
        )
    }
    }

    fun readImmersionState(): EpubImmersionState = EpubImmersionState(
        keepScreenOn = readerKeepScreenOn.value,
        screenBrightness = readerScreenBrightness.value,
        statusBarEnabled = readerStatusBarEnabled.value,
        volumeKeysNavigation = displaySettings.value.volumeKeysNavigation,
        pageTurnAnimation = displaySettings.value.pageTurnAnimation,
        supportsBrightnessControl = windowState.supportsBrightnessControl,
        supportsKeepScreenOn = windowState.supportsKeepScreenOn,
        isMobile = platformType == PlatformType.MOBILE,
    )

    suspend fun applyImmersionPatch(patch: EpubImmersionPatch): EpubImmersionState {
        patch.keepScreenOn?.let {
            readerKeepScreenOn.value = it
            settingsRepository.putReaderKeepScreenOn(it)
        }
        if (patch.clearScreenBrightness) {
            readerScreenBrightness.value = null
            settingsRepository.putReaderScreenBrightness(null)
        } else if (patch.screenBrightness != null) {
            val clamped = clampBrightness(patch.screenBrightness)
            readerScreenBrightness.value = clamped
            settingsRepository.putReaderScreenBrightness(clamped)
        }
        patch.statusBarEnabled?.let {
            readerStatusBarEnabled.value = it
            settingsRepository.putReaderStatusBarEnabled(it)
        }
        if (patch.volumeKeysNavigation != null || patch.pageTurnAnimation != null) {
            val updated = displaySettings.value.copy(
                volumeKeysNavigation = patch.volumeKeysNavigation ?: displaySettings.value.volumeKeysNavigation,
                pageTurnAnimation = patch.pageTurnAnimation ?: displaySettings.value.pageTurnAnimation,
            )
            displaySettings.value = updated
            epubSettingsRepository.putDisplaySettings(updated)
        }
        return readImmersionState()
    }

    fun readTypographyState(): EpubTypographyState = EpubTypographyState(
        paragraphSpacingEm = displaySettings.value.clampedParagraphSpacingEm,
        firstLineIndent = displaySettings.value.firstLineIndent,
        letterSpacingEm = displaySettings.value.clampedLetterSpacingEm,
        textAlign = displaySettings.value.textAlign,
        chineseConversion = displaySettings.value.chineseConversion,
    )

    suspend fun applyTypographyPatch(patch: EpubTypographyPatch): EpubTypographyState {
        val current = displaySettings.value
        val updated = current.copy(
            paragraphSpacingEm = (patch.paragraphSpacingEm ?: current.paragraphSpacingEm).coerceIn(0f, 2f),
            firstLineIndent = patch.firstLineIndent ?: current.firstLineIndent,
            letterSpacingEm = (patch.letterSpacingEm ?: current.letterSpacingEm).coerceIn(0f, 0.25f),
            textAlign = patch.textAlign ?: current.textAlign,
            chineseConversion = patch.chineseConversion ?: current.chineseConversion,
        )
        displaySettings.value = updated
        epubSettingsRepository.putDisplaySettings(updated)
        return readTypographyState()
    }

}

interface EpubReaderState {
    val state: StateFlow<LoadState<Unit>>
    val book: StateFlow<KomeliaBook?>
    val contentReady: StateFlow<Boolean>
    val backgroundColor: StateFlow<Color>
    suspend fun initialize(navigator: Navigator)
    fun onWebviewCreated(webview: KomeliaWebview)
    fun onBackButtonPress()
    fun closeWebview()
    fun sendReaderCommand(command: String) {}
    fun updateImeBottom(bottomDp: Int) {}
    fun dispose() {}
}
