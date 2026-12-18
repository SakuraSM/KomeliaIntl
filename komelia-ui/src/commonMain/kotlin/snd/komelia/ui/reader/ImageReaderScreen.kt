package snd.komelia.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LoadState
import snd.komelia.ui.LoadState.Success
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.LocalWindowState
import snd.komelia.ui.MainScreen
import snd.komelia.ui.book.bookScreen
import snd.komelia.ui.color.view.ColorCorrectionScreen
import snd.komelia.ui.common.components.ErrorContent
import snd.komelia.ui.platform.PlatformTitleBar
import snd.komelia.ui.platform.canIntegrateWithSystemBar
import snd.komelia.ui.reader.image.ReaderViewModel
import snd.komelia.ui.newReaderSessionId
import snd.komelia.reader.READER_KIND_IMAGE
import snd.komelia.ui.reader.image.PageShareAction
import snd.komelia.ui.reader.image.common.ReaderContent
import snd.komelia.ui.reader.session.rememberReaderSessionEffect
import snd.komga.client.book.KomgaBookId
import snd.komga.client.book.MediaProfile.DIVINA
import snd.komga.client.book.MediaProfile.EPUB
import snd.komga.client.book.MediaProfile.PDF
import kotlin.jvm.Transient

internal fun isImageReaderBook(book: KomeliaBook): Boolean =
    book.media.mediaProfile == DIVINA || book.media.mediaProfile == PDF || book.media.epubDivinaCompatible

fun readerScreen(
    book: KomeliaBook,
    markReadProgress: Boolean,
    bookSiblingsContext: BookSiblingsContext? = null,
): Screen {
    val context = bookSiblingsContext ?: BookSiblingsContext.Series
    val mediaProfile = book.media.mediaProfile
    return when {
        isImageReaderBook(book) -> {
            ImageReaderScreen(
                bookId = book.id,
                book = book,
                markReadProgress = markReadProgress,
                bookSiblingsContext = context
            )
        }
        mediaProfile == EPUB -> EpubScreen(
            bookId = book.id,
            bookSiblingsContext = context,
            markReadProgress = markReadProgress,
            book = book
        )

        else -> error("Unsupported book format")
    }
}

class ImageReaderScreen(
    private val bookId: KomgaBookId,
    @Transient
    private val book: KomeliaBook? = null,
    private val bookSiblingsContext: BookSiblingsContext,
    private val markReadProgress: Boolean = true,
) : Screen {

    private var sessionId: String? = newReaderSessionId()
    override val key: ScreenKey
        get() = "image-reader:${bookId.value}:${if (markReadProgress) "tracked" else "incognito"}:${sessionId ?: newReaderSessionId().also { sessionId = it }}"

    private companion object {
        private const val serialVersionUID = -4560914891045483052L
    }

    @Composable
    override fun Content() {
        val coroutineScope = rememberCoroutineScope()
        val navigator = LocalNavigator.currentOrThrow
        val exitController = remember { ReaderExitController() }
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel(bookId.value) {
            viewModelFactory.getBookReaderViewModel(
                book = book,
                navigator = navigator,
                markReadProgress = markReadProgress,
                bookSiblingsContext = bookSiblingsContext
            )
        }

        //FIXME: do outside of composition? No proper multiplatform way to do it in viewmodel
        // restore current book when app process is killed in background on Android
        var currentBookId by rememberSaveable(bookId.value) { mutableStateOf(bookId.value) }
        val lastModeHint = rememberSaveable(bookId.value) { mutableStateOf<String?>(null) }
        LaunchedEffect(bookId) {
            val bookId = KomgaBookId(currentBookId)
            vm.initialize(bookId)
            val book = vm.readerState.booksState.value?.currentBook
            if (book != null && !isImageReaderBook(book)) {
                navigator.replace(
                    readerScreen(
                        book = book,
                        bookSiblingsContext = bookSiblingsContext,
                        markReadProgress = markReadProgress
                    )
                )
                return@LaunchedEffect
            }
            vm.readerState.booksState.filterNotNull()
                .collect { currentBookId = it.currentBook.id.value }
        }

        val vmState = vm.readerState.state.collectAsState(Dispatchers.Main.immediate)
        val currentBook = vm.readerState.booksState.collectAsState().value?.currentBook
        val activeBookId = currentBook?.id?.value ?: currentBookId
        val activeBookTitle = currentBook?.metadata?.title ?: book?.metadata?.title.orEmpty()
        val sessionHandle = rememberReaderSessionEffect(
            bookId = activeBookId,
            bookTitle = activeBookTitle,
            readerKind = READER_KIND_IMAGE,
            incognito = !markReadProgress,
            statsRepository = viewModelFactory.getReadingStatsRepository(),
        )
        val readProgressPage = vm.readerState.readProgressPage.collectAsState().value
        LaunchedEffect(activeBookId, readProgressPage) {
            sessionHandle.reportActivity()
        }

        Column(
            modifier = Modifier
                .pointerInput(sessionHandle) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            sessionHandle.reportActivity()
                        }
                    }
                }
                .onPreviewKeyEvent {
                    sessionHandle.reportActivity()
                    false
                }
        ) {
            PlatformTitleBar(Modifier.zIndex(10f), false) {
                if (snd.komelia.ui.LocalMacOS.current) {
                    val isFullscreen = LocalWindowState.current.isFullscreen.collectAsState(false)
                    if (!isFullscreen.value) MacReaderTitleBar(onExit = currentBook?.let { book ->
                        { onExit(navigator, book, exitController, lastModeHint) }
                    })
                } else if (canIntegrateWithSystemBar()) {
                    val isFullscreen = LocalWindowState.current.isFullscreen.collectAsState(false)
                    if (currentBook != null && !isFullscreen.value) {
                        TitleBarContent(
                            title = currentBook.metadata.title,
                            onExit = { onExit(navigator, currentBook, exitController, lastModeHint) }
                        )
                    }
                }
            }

            when (val result = vmState.value) {
                is LoadState.Error -> ErrorContent(
                    exception = result.exception,
                    onExit = { onExit(navigator, currentBook, exitController, lastModeHint) },
                    onReload = { coroutineScope.launch { vm.initialize(bookId) } }
                )

                LoadState.Loading, LoadState.Uninitialized -> LoadIndicator()
                is Success -> ReaderScreenContent(vm, exitController, lastModeHint)
            }
        }
    }

    @Composable
    private fun ReaderScreenContent(vm: ReaderViewModel, exitController: ReaderExitController, lastModeHint: MutableState<String?>) {
        val navigator = LocalNavigator.currentOrThrow

        ReaderContent(
            lastModeHint = lastModeHint,
            modeHintPreference = vm.modeHintPreference,
            modeActions = vm.modeActions,
            commonReaderState = vm.readerState,
            pagedReaderState = vm.pagedReaderState,
            continuousReaderState = vm.continuousReaderState,
            panelsReaderState = vm.panelsReaderState,
            screenScaleState = vm.screenScaleState,
            onnxRuntimeSettingsState = vm.onnxRuntimeSettingsState,
            isColorCorrectionActive = vm.colorCorrectionIsActive.collectAsState(false).value,
            onColorCorrectionClick = {
                vm.readerState.booksState.value?.currentBook?.let { book ->
                    val page = vm.readerState.readProgressPage.value
                    navigator push ColorCorrectionScreen(book.id, page)
                }
            },
            onExit = { onExit(navigator, vm.readerState.booksState.value?.currentBook, exitController, lastModeHint) },
            pageShareAction = vm.pageShareState?.let {
                PageShareAction(it.isSharing.collectAsState().value, vm::shareCurrentPage)
            },
        )
    }

    @Composable
    private fun LoadIndicator() {
        var showLoadIndicator by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(100)
            showLoadIndicator = true
        }

        if (showLoadIndicator)
            Box(
                contentAlignment = Alignment.TopStart,
                modifier = Modifier.fillMaxSize()
            ) {
                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    trackColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .3f),
                    modifier = Modifier.scale(scaleX = 1f, scaleY = 3f).fillMaxWidth()
                )
            }

    }

    private fun onExit(
        navigator: Navigator,
        book: KomeliaBook?,
        exitController: ReaderExitController,
        lastModeHint: MutableState<String?>,
    ) {
        val action = exitController.requestExit(navigator.canPop, book != null)
        // Reset only this session's event token; the last displayed configuration stays in settings.
        if (action != ReaderExitAction.Ignore) lastModeHint.value = null
        when (action) {
            ReaderExitAction.Pop -> navigator.pop()
            ReaderExitAction.RestoreBookDetails -> navigator.replace(MainScreen(bookScreen(checkNotNull(book))))
            ReaderExitAction.Ignore -> Unit
        }
    }
}
