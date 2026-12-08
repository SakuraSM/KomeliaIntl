package snd.komelia.ui.reader.image

import androidx.compose.ui.unit.IntSize
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile
import snd.komelia.AppNotifications
import snd.komelia.color.repository.BookColorCorrectionRepository
import snd.komelia.image.BookImageLoader
import snd.komelia.image.KomeliaPanelDetector
import snd.komelia.image.KomeliaUpscaler
import snd.komelia.image.ReaderImageFactory
import snd.komelia.image.PageShareService
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.komga.api.KomgaReadListApi
import snd.komelia.komga.api.KomgaSeriesApi
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.onnxruntime.OnnxRuntime
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.ImageReaderSettingsRepository
import snd.komelia.settings.model.ReaderType.CONTINUOUS
import snd.komelia.settings.model.ReaderType.PAGED
import snd.komelia.settings.model.ReaderType.PANELS
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LoadState
import snd.komelia.ui.reader.image.continuous.ContinuousReaderState
import snd.komelia.ui.reader.image.paged.PagedReaderState
import snd.komelia.ui.reader.image.panels.PanelsReaderState
import snd.komelia.ui.settings.imagereader.onnxruntime.OnnxRuntimeSettingsState
import snd.komga.client.book.KomgaBookId

private val cleanupScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
private val logger = KotlinLogging.logger { }

class ReaderViewModel(
    book: KomeliaBook?,
    bookApi: KomgaBookApi,
    seriesApi: KomgaSeriesApi,
    readListApi: KomgaReadListApi,
    navigator: Navigator,
    appNotifications: AppNotifications,
    readerSettingsRepository: ImageReaderSettingsRepository,
    imageLoader: BookImageLoader,
    readerImageFactory: ReaderImageFactory,
    markReadProgress: Boolean,
    currentBookId: MutableStateFlow<KomgaBookId?>,
    bookSiblingsContext: BookSiblingsContext,
    colorCorrectionRepository: BookColorCorrectionRepository,
    private val onnxRuntime: OnnxRuntime?,
    private val panelDetector: KomeliaPanelDetector?,
    private val upscaler: KomeliaUpscaler?,
    val colorCorrectionIsActive: Flow<Boolean>,
    pageShareService: PageShareService? = null,
    commonSettingsRepository: CommonSettingsRepository? = null,
) : ScreenModel {
    val pageShareState = pageShareService?.let {
        ReaderPageShareState(bookApi, it, appNotifications, screenModelScope)
    }

    val modeHintPreference = snd.komelia.ui.settings.imagereader.ReaderModeHintPreference(readerSettingsRepository, appNotifications, screenModelScope)
    private var modeChoiceGeneration = 0
    val modeActions = snd.komelia.ui.reader.image.settings.ReaderModeActions(
        selectType = { type -> modeChoiceGeneration++; readerState.onReaderTypeChange(type) },
        selectPagedLayout = { layout ->
            val generation = ++modeChoiceGeneration
            screenModelScope.launch {
                appNotifications.runCatchingToNotifications { readerSettingsRepository.putPagedReaderDisplayLayout(layout) }
                    .onSuccess {
                        if (generation == modeChoiceGeneration) {
                            if (readerState.readerType.value == PAGED) pagedReaderState.onLayoutChange(layout)
                            else readerState.onReaderTypeChange(PAGED)
                        }
                    }
            }
        },
    )
    val screenScaleState = ScreenScaleState()
    private val pageChangeFlow = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    val onnxRuntimeSettingsState = upscaler?.let {
        OnnxRuntimeSettingsState(
            onnxRuntimeInstaller = null,
            onnxModelDownloader = null,
            onnxRuntime = onnxRuntime,
            upscaler = upscaler,
            panelDetector = panelDetector,
            settingsRepository = readerSettingsRepository,
            coroutineScope = screenModelScope,
        )
    }

    val readerState: ReaderState = ReaderState(
        initialBook = book,
        bookApi = bookApi,
        seriesApi = seriesApi,
        readListApi = readListApi,
        navigator = navigator,
        appNotifications = appNotifications,
        readerSettingsRepository = readerSettingsRepository,
        currentBookId = currentBookId,
        markReadProgress = markReadProgress,
        stateScope = screenModelScope,
        bookSiblingsContext = bookSiblingsContext,
        colorCorrectionRepository = colorCorrectionRepository,
        pageChangeFlow = pageChangeFlow,
        commonSettingsRepository = commonSettingsRepository,
    )

    val pagedReaderState = PagedReaderState(
        cleanupScope = cleanupScope,
        readerState = readerState,
        appNotifications = appNotifications,
        settingsRepository = readerSettingsRepository,
        imageLoader = imageLoader,
        pageChangeFlow = pageChangeFlow,
        screenScaleState = screenScaleState,
    )
    val panelsReaderState = panelDetector?.let { panelDetector ->
        if (!panelDetector.isAvailable.value) null
        else
            PanelsReaderState(
                cleanupScope = cleanupScope,
                readerState = readerState,
                appNotifications = appNotifications,
                settingsRepository = readerSettingsRepository,
                imageLoader = imageLoader,
                pageChangeFlow = pageChangeFlow,
                screenScaleState = screenScaleState,
                onnxRuntimeRfDetr = panelDetector
            )
    }
    val continuousReaderState = ContinuousReaderState(
        cleanupScope = cleanupScope,
        readerState = readerState,
        imageLoader = imageLoader,
        settingsRepository = readerSettingsRepository,
        notifications = appNotifications,
        readerImageFactory = readerImageFactory,
        pageChangeFlow = pageChangeFlow,
        screenScaleState = screenScaleState,
    )

    suspend fun initialize(bookId: KomgaBookId) {
        val currentState = readerState.state.value
        if (currentState is LoadState.Success || currentState == LoadState.Loading) return

        onnxRuntimeSettingsState?.initialize()
        readerState.initialize(bookId)
        screenScaleState.areaSize.takeWhile { it == IntSize.Zero }.collect()

        readerState.readerType.onEach {
            readerState.initializedReaderType.value = null
            stopAllReaderModeStates()
            when (it) {
                PAGED -> pagedReaderState.initialize()
                CONTINUOUS -> continuousReaderState.initialize()
                PANELS -> {
                    if (panelsReaderState == null) {
                        logger.warn { "onnx runtime was not provided. Falling back to paged reader" }
                        readerState.onReaderTypeChange(PAGED, notify = false)
                    } else {
                        panelsReaderState.initialize()
                    }
                }
            }
            if (readerState.readerType.value == it) readerState.initializedReaderType.value = it
        }.launchIn(screenModelScope)
    }

    private fun stopAllReaderModeStates() {
        pagedReaderState.stop()
        continuousReaderState.stop()
        panelsReaderState?.stop()

    }

    fun shareCurrentPage() {
        val currentBook = readerState.booksState.value?.currentBook ?: return
        pageShareState?.share(currentBook.id, readerState.readProgressPage.value)
    }

    override fun onDispose() {
        stopAllReaderModeStates()
        readerState.onDispose()
        panelDetector?.closeCurrentSession()
        upscaler?.closeCurrentSession()
    }
}
