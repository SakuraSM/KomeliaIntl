package snd.komelia.ui.reader.epub

import androidx.compose.ui.graphics.Color
import snd.komelia.settings.model.EpubDisplaySettings
import cafe.adriel.voyager.navigator.Navigator
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import io.github.oshai.kotlinlogging.KotlinLogging
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_epub_preface
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.name
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.getString
import snd.komelia.AppWindowState
import snd.komelia.codepointsCount
import snd.komelia.fonts.UserFont
import snd.komelia.fonts.UserFontsRepository
import snd.komelia.fonts.getSystemFontNames
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.AccountReaderAnnotationRepository
import snd.komelia.reader.convertLegacyTtsuAnnotations
import snd.komelia.resolve
import snd.komelia.settings.EpubReaderSettingsRepository
import snd.komelia.settings.model.TtsuReaderSettings
import snd.komelia.settings.model.TtsuUserFont
import snd.komelia.image.PageShareService
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LoadState
import snd.komelia.ui.MainScreen
import snd.komelia.ui.book.BookScreen
import snd.komelia.ui.book.bookScreen
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.PlatformType.WEB_KOMF
import snd.komga.client.book.KomgaBookId
import snd.komga.client.book.KomgaBookReadProgressUpdateRequest
import snd.komga.client.book.R2Device
import snd.komga.client.book.R2Location
import snd.komga.client.book.R2Locator
import snd.komga.client.book.R2LocatorText
import snd.komga.client.book.R2Positions
import snd.komga.client.book.R2Progression
import snd.komga.client.book.WPLink
import snd.komga.client.book.WPPublication
import snd.webview.KomeliaWebview
import snd.webview.ResourceLoadResult
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

private val logger = KotlinLogging.logger {}
class TtsuReaderState(
    bookId: KomgaBookId,
    book: KomeliaBook?,
    private val bookApi: KomgaBookApi,
    private val markReadProgress: Boolean,
    private val serverUrl: StateFlow<String>,
    private val epubSettingsRepository: EpubReaderSettingsRepository,
    private val displaySettings: StateFlow<EpubDisplaySettings>,
    private val localeTag: String?,
    private val fontsRepository: UserFontsRepository,
    private val windowState: AppWindowState,
    private val platformType: PlatformType,
    private val coroutineScope: CoroutineScope,
    private val bookSiblingsContext: BookSiblingsContext,
    private val chromeAppearance: StateFlow<EpubChromeAppearance> = MutableStateFlow(EpubChromeAppearance()),
    private val consumeInitialChapter: () -> String? = { null },
    private val consumeInitialAnnotationId: () -> String? = { null },
    private val consumeFocusAnnotationId: () -> String? = { null },
    private val readImmersionState: () -> EpubImmersionState = {
        EpubImmersionState(
            keepScreenOn = false,
            screenBrightness = null,
            statusBarEnabled = true,
            volumeKeysNavigation = displaySettings.value.volumeKeysNavigation,
            pageTurnAnimation = displaySettings.value.pageTurnAnimation,
            supportsBrightnessControl = windowState.supportsBrightnessControl,
            supportsKeepScreenOn = windowState.supportsKeepScreenOn,
            isMobile = platformType == PlatformType.MOBILE,
        )
    },
    private val applyImmersionPatch: suspend (EpubImmersionPatch) -> EpubImmersionState = { readImmersionState() },
    private val annotationRepository: ReaderAnnotationRepository = InMemoryReaderAnnotationRepository(),
    private val bookmarkRepository: ReaderBookmarkRepository = InMemoryReaderBookmarkRepository(),
    private val readTypographyState: () -> EpubTypographyState = {
        EpubTypographyState(
            paragraphSpacingEm = displaySettings.value.clampedParagraphSpacingEm,
            firstLineIndent = displaySettings.value.firstLineIndent,
            letterSpacingEm = displaySettings.value.clampedLetterSpacingEm,
            textAlign = displaySettings.value.textAlign,
            chineseConversion = displaySettings.value.chineseConversion,
        )
    },
    private val applyTypographyPatch: suspend (EpubTypographyPatch) -> EpubTypographyState = { readTypographyState() },
    private val pageShareService: PageShareService? = null,
    private val onUserActivity: () -> Unit = {},
    private val onBookCompleted: suspend (bookId: String, bookTitle: String) -> Unit = { _, _ -> },
) : EpubReaderState {
    override val state = MutableStateFlow<LoadState<Unit>>(LoadState.Uninitialized)
    override val book = MutableStateFlow(book)
    override val backgroundColor = MutableStateFlow(Color.White)
    override val contentReady = MutableStateFlow(true)

    val bookId = MutableStateFlow(bookId)
    private val webview = MutableStateFlow<KomeliaWebview?>(null)
    private val epubLoadTask = CompletableDeferred<TtuEpubData>()
    private var epubLoadJob: Job? = null
    private var webviewLoadJob: Job? = null
    private var exitSession = EpubExitSession()
    private var activeCommandChannel: EpubCommandChannel? = null
    private var lastImeBottomDp: Int = 0
    private val availableSystemFonts = MutableStateFlow<List<String>>(emptyList())
    private val selectedFontFile = MutableStateFlow<PlatformFile?>(null)
    private val navigator = MutableStateFlow<Navigator?>(null)
    private val legacySettingsMutex = Mutex()

    @OptIn(ExperimentalResourceApi::class)
    override suspend fun initialize(navigator: Navigator) {
        this.navigator.value = navigator
        if (platformType == PlatformType.MOBILE) {
            val immersive = displaySettings.value.immersiveMode
            windowState.setFullscreen(immersive, hideNavigationBar = immersive)
        }
        if (state.value !is LoadState.Uninitialized) return

        state.value = LoadState.Loading
        try {
            runCatching { epubSettingsRepository.getTtsuReaderSettings() }.getOrNull()?.let {
                backgroundColor.value = ttsuReaderBackground(it)
            }
            Res.getUri("files/ttsu.html")
            if (book.value == null) book.value = bookApi.getOne(bookId.value)
            availableSystemFonts.value = getSystemFontNames()
            state.value = LoadState.Success(Unit)
            epubLoadJob = coroutineScope.launch {
                try {
                    epubLoadTask.complete(generateEpubHtml(bookId.value))
                } catch (cancelled: CancellationException) {
                    epubLoadTask.cancel(cancelled)
                    throw cancelled
                } catch (error: Exception) {
                    if (epubLoadTask.completeExceptionally(error)) failLoad(error)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failLoad(error)
        }
    }

    private fun failLoad(error: Exception) {
        logger.catching(error)
        state.value = LoadState.Error(error)
        dispose()
    }

    override fun onWebviewCreated(webview: KomeliaWebview) {
        exitSession.retire()
        activeCommandChannel?.close()
        val session = EpubExitSession()
        val commandChannel = EpubCommandChannel()
        exitSession = session
        activeCommandChannel = commandChannel
        if (lastImeBottomDp > 0) commandChannel.updateImeBottom(lastImeBottomDp)
        this.webview.value = webview
        webviewLoadJob?.cancel()
        webviewLoadJob = coroutineScope.launch {
            try {
                loadEpub(webview, session, commandChannel)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (exitSession === session && this@TtsuReaderState.webview.value === webview) failLoad(error)
            }
        }
    }

    override fun sendReaderCommand(command: String) {
        activeCommandChannel?.enqueue(command)
    }

    override fun updateImeBottom(bottomDp: Int) {
        lastImeBottomDp = bottomDp.coerceAtLeast(0)
        activeCommandChannel?.updateImeBottom(lastImeBottomDp)
    }

    override fun onBackButtonPress() {
        if (!exitSession.requestExit()) closeWebview()
    }

    override fun closeWebview() {
        if (!exitSession.retire()) return
        retireReader()

        navigator.value?.let { nav ->
            if (nav.canPop) nav.pop()
            else {
                val screen = book.value?.let { bookScreen(book = it, bookSiblingsContext = bookSiblingsContext) }
                    ?: BookScreen(bookId = bookId.value, bookSiblingsContext = bookSiblingsContext)
                nav.replaceAll(MainScreen(screen))
            }
        }
    }

    override fun dispose() {
        if (exitSession.retire()) retireReader()
    }

    private fun retireReader() {
        activeCommandChannel?.close()
        activeCommandChannel = null
        webviewLoadJob?.cancel()
        epubLoadJob?.cancel()
        if (!epubLoadTask.isCompleted) epubLoadTask.cancel()
        val closing = webview.value
        webview.value = null
        closing?.navigate("about:blank")
        closing?.close()
        if (platformType == PlatformType.MOBILE) windowState.setFullscreen(false)
    }

    internal suspend fun markBookCompleted() {
        if (markReadProgress) {
            bookApi.markReadProgress(bookId.value, KomgaBookReadProgressUpdateRequest(completed = true))
            onBookCompleted(bookId.value.value, book.value?.metadata?.title.orEmpty())
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun loadEpub(webview: KomeliaWebview, session: EpubExitSession, commandChannel: EpubCommandChannel) {
        webview.bind<Unit, Boolean>("waitForReaderExit") { session.awaitRequest() }
        bindEpubImmersionBridge(
            webview = webview,
            commandChannel = commandChannel,
            windowState = windowState,
            platformType = platformType,
            readState = readImmersionState,
            applyPatch = applyImmersionPatch,
            onUserActivity = onUserActivity,
        )
        bindEpubStudyBridge(
            webview = webview,
            bookIdProvider = { bookId.value.value },
            bookTitleProvider = { book.value?.metadata?.title.orEmpty() },
            annotationRepository = annotationRepository,
            windowState = windowState,
            readTypographyState = readTypographyState,
            applyTypographyPatch = applyTypographyPatch,
            migrateLegacyAnnotations = ::migrateLegacyTtsuBookAnnotations,
            pageShareService = pageShareService,
            consumeInitialAnnotationId = consumeFocusAnnotationId,
            incognito = !markReadProgress,
        )
        bindEpubBookmarkBridge(
            webview = webview,
            bookIdProvider = { bookId.value.value },
            bookTitleProvider = { book.value?.metadata?.title.orEmpty() },
            bookmarkRepository = bookmarkRepository,
            incognito = !markReadProgress,
        )
        webview.bind<Unit, String>("getCurrentBookId") { bookId.value.value }
        webview.bind<Unit, String?>("getLocale") { localeTag }
        webview.bind<Unit, TtuBookData>("getBookData") {
            val data = epubLoadTask.await()
            TtuBookData(
                id = bookId.value.value,
                title = requireNotNull(book.value?.metadata?.title),
                styleSheet = data.stylesheet,
                elementHtml = data.element.html(),
                imageUrls = data.images.map { it.toString() },
                coverImage = null,
                hasThumb = false,
                characters = data.characterCount,
                sections = data.sections,
                toc = ttuNavigationEntries(data.manifest.toc, data.manifest.readingOrder),
                lastBookModified = Clock.System.now().toEpochMilliseconds(),
                lastBookOpen = Clock.System.now().toEpochMilliseconds()
            )
        }

        webview.bind<Unit, EpubChromeAppearance>("getChromeAppearance") { chromeAppearance.value }
        webview.bind<Unit, TtsuReaderSettings>("getSettings") { getReaderSettings() }
        webview.bind<TtsuReaderSettings, Unit>("putSettings") { putReaderSettings(it) }
        webview.bind<Unit, TtuBookmarkData>("getBookmark") { getBookmark() }

        webview.bind<TtuBookmarkData, Unit>("putBookmark") { if (markReadProgress) putBookmark(it) }

        webview.bind<Unit, Unit>("closeBook") { closeWebview() }

        webview.bind<Unit, List<String>>("getAvailableFonts") {
            availableSystemFonts.value
        }

        webview.bind<Unit, String?>("openFilePickerForFonts") {
            val file: PlatformFile? = FileKit.openFilePicker(
                type = FileKitType.File(listOf("ttf", "otf", "woff2", "woff")),
                mode = FileKitMode.Single
            )
            selectedFontFile.value = file
            file?.name?.substringBeforeLast(".")
        }

        webview.bind<String, TtsuUserFont>("saveSelectedFont") { name ->
            val selectedFile = requireNotNull(selectedFontFile.value)
            val userFont = requireNotNull(UserFont.saveFontToAppDirectory(name, selectedFile))
            fontsRepository.putFont(userFont)
            TtsuUserFont(
                displayName = userFont.name,
                familyName = userFont.canonicalName,
                path = "/userfonts/${userFont.name}".encodeURLPath(),
                fileName = userFont.path.name
            )
        }
        webview.bind<Unit, List<TtsuUserFont>>("getStoredFonts") {
            fontsRepository.getAllFonts().map {
                TtsuUserFont(
                    displayName = it.name,
                    familyName = it.canonicalName,
                    path = "/userfonts/${it.name}".encodeURLPath(),
                    fileName = it.path.name
                )
            }
        }

        webview.bind<TtsuUserFont, Unit>("removeStoredFont") { font ->
            fontsRepository.getFont(font.displayName)?.let {
                it.deleteFontFile()
                fontsRepository.deleteFont(it)
            }
        }

        webview.bind<Unit, Boolean>("isFullscreenAvailable") {
            platformType == PlatformType.DESKTOP
        }
        webview.bind<Unit, Boolean>("isFullscreen") {
            windowState.isFullscreen.first()
        }
        webview.bind<Boolean, Unit>("setFullscreen") {
            windowState.setFullscreen(it, hideNavigationBar = displaySettings.value.immersiveMode)
        }

        webview.bind<Unit, Unit>("completeBook") {
            markBookCompleted()
            closeWebview()
        }

        webview.registerRequestInterceptor { request ->
            runCatching {
                val urlString = request.url.toString()
                when {
                    urlString == "http://komelia/ttsu.html" -> {
                        val bytes = Res.readBytes("files/ttsu.html")
                        ResourceLoadResult(data = bytes, contentType = "text/html")
                    }

                    urlString == "http://komelia/favicon.ico" -> null

                    urlString.startsWith("http://komelia/userfonts") -> {
                        val fontName = request.url.rawSegments.last()
                        val font = fontsRepository.getFont(fontName)?.let {
                            ResourceLoadResult(
                                data = it.getBytes(),
                                contentType = null
                            )
                        }
                        font
                    }

                    isBookResourceRequest(urlString) -> proxyResourceRequest(bookApi, urlString, serverUrl)
                    urlString.startsWith("http://komelia") -> error("invalid request uri $urlString")
                    else -> proxyResourceRequest(bookApi, urlString, serverUrl)
                }
            }.onFailure { logger.catching(it) }.getOrNull()
        }

        webview.navigate("http://komelia/ttsu.html")
        webview.start()
    }

    internal suspend fun getReaderSettings(): TtsuReaderSettings {
        val currentBookId = bookId.value.value
        if (markReadProgress && currentBookId.isNotBlank()) {
            migrateLegacyTtsuBookAnnotations(currentBookId)
        }
        val settings = epubSettingsRepository.getTtsuReaderSettings()
        backgroundColor.value = ttsuReaderBackground(settings)
        return if (accountScoped || !markReadProgress) settings.copy(annotationsByBook = emptyMap()) else settings
    }

    internal suspend fun putReaderSettings(settings: TtsuReaderSettings) {
        legacySettingsMutex.withLock {
            val stored = epubSettingsRepository.getTtsuReaderSettings()
            val currentBookId = bookId.value.value
            val sanitized = settings.copy(
                annotationsByBook = if (!accountScoped && markReadProgress && currentBookId.isNotBlank()) {
                    stored.annotationsByBook - currentBookId
                } else {
                    stored.annotationsByBook
                }
            )
            backgroundColor.value = ttsuReaderBackground(sanitized)
            epubSettingsRepository.putTtsuReaderSettings(sanitized)
        }
    }

    private val accountScoped get() = annotationRepository is AccountReaderAnnotationRepository

    internal suspend fun migrateLegacyTtsuBookAnnotations(targetBookId: String) {
        if (accountScoped || !markReadProgress || targetBookId.isBlank()) return
        legacySettingsMutex.withLock {
            val currentSettings = epubSettingsRepository.getTtsuReaderSettings()
            val hasEntry = targetBookId in currentSettings.annotationsByBook
            val legacy = currentSettings.annotationsByBook[targetBookId].orEmpty()
            if (legacy.isNotEmpty()) {
                val existingIds = annotationRepository.getByBook(targetBookId).mapTo(mutableSetOf()) { it.id }
                val converted = convertLegacyTtsuAnnotations(targetBookId, legacy, existingIds)
                for (annotation in converted) {
                    annotationRepository.upsert(annotation)
                }
            }
            if (hasEntry) {
                epubSettingsRepository.putTtsuReaderSettings(
                    currentSettings.copy(annotationsByBook = currentSettings.annotationsByBook - targetBookId)
                )
            }
        }
    }

    private suspend fun getBookmark(): TtuBookmarkData {
        val data = epubLoadTask.await()
        val initialChapter = consumeInitialChapter()
        val initialAnnotationId = consumeInitialAnnotationId()
        val targetAnnotation = initialAnnotationId?.takeIf { markReadProgress }?.let { id ->
            migrateLegacyTtsuBookAnnotations(bookId.value.value)
            annotationRepository.getByBook(bookId.value.value).firstOrNull { it.id == id }
        }
        val targetHref = targetAnnotation?.chapterHref?.ifBlank { null } ?: initialChapter
        if (targetHref != null) {
            val resource = epubResourceName(targetHref).substringBefore('#')
            val index = data.manifest.readingOrder.indexOfFirst { link ->
                link.href?.let { epubResourceName(it).substringBefore('#') } == resource
            }
            if (index >= 0) {
                val link = data.manifest.readingOrder[index]
                val chapterHref = requireNotNull(link.href)
                val chapter = data.element.getElementById(chapterHref)
                val precedingCharacters = data.manifest.readingOrder.take(index).sumOf { entry ->
                    entry.href?.let { data.element.getElementById(it) }?.let(::charCountForElement) ?: 0L
                }
                val chapterChars = chapter?.let(::charCountForElement) ?: 0L
                val explored = if (targetAnnotation != null) {
                    val startChar = targetAnnotation.startCharacter
                    when {
                        startChar in precedingCharacters..(precedingCharacters + chapterChars) &&
                            (startChar > precedingCharacters || precedingCharacters == 0L) -> startChar
                        startChar > 0L && startChar < chapterChars -> precedingCharacters + startChar
                        targetAnnotation.quoteText.isNotBlank() && chapter != null -> {
                            val needle = targetAnnotation.quoteText.trim().lineSequence().firstOrNull().orEmpty().take(16)
                            val before = if (needle.isNotEmpty()) charCountForElementBeforeText(chapter, needle) else 0L
                            if (before < chapterChars) precedingCharacters + before else precedingCharacters
                        }
                        else -> precedingCharacters
                    }
                } else {
                    val fragment = targetHref.substringAfter('#', "")
                    val anchor = if (fragment.isBlank()) null else chapter?.getElementById(fragment)
                    val inChapter = if (chapter != null && anchor != null) charCountForElement(epubPrefixBeforeElement(chapter, anchor)) else 0L
                    precedingCharacters + inChapter
                }
                val fragment = if (targetAnnotation == null) targetHref.substringAfter('#', "") else ""
                val resolvedInitialHref = when {
                    explored > precedingCharacters -> null
                    fragment.isNotBlank() -> "$chapterHref#$fragment"
                    else -> chapterHref
                }
                return TtuBookmarkData(
                    bookId = bookId.value.value,
                    scrollX = null,
                    scrollY = null,
                    exploredCharCount = explored,
                    progress = if (data.characterCount > 0) explored.toDouble() / data.characterCount else 0.0,
                    lastBookmarkModified = Clock.System.now().toEpochMilliseconds(),
                    chapterIndex = index,
                    chapterReference = chapterHref,
                    initialChapterHref = resolvedInitialHref,
                )
            }
        }
        val progress = bookApi.getReadiumProgression(bookId.value)
            ?: return TtuBookmarkData(
                bookId = bookId.value.value,
                scrollX = null,
                scrollY = null,
                exploredCharCount = 0,
                progress = 0.0,
                lastBookmarkModified = Clock.System.now().toEpochMilliseconds(),
                chapterIndex = 0,
                chapterReference = requireNotNull(data.manifest.readingOrder.first().href),
            )

        val chapterIndex = data.manifest.readingOrder
            .indexOfFirst { it.href?.let(::epubResourceName) == epubResourceName(progress.locator.href) }
            .takeIf { it >= 0 }
            ?: 0
        val section = data.sections[chapterIndex]
        val totalProgress = progress.locator.locations?.totalProgression?.toDouble() ?: .0
        val bookCharCount = data.characterCount

        val exploredCharCount = if (progress.locator.text != null) {
            val sectionExploredChars: Long = data.element.getElementById(section.reference)?.let { sectionElement ->
                (progress.locator.text?.before ?: progress.locator.text?.before)?.let {
                    charCountForElementBeforeText(sectionElement, it)
                }
            } ?: 0L
            section.startCharacter + sectionExploredChars
        } else (bookCharCount * totalProgress).roundToLong()


        return TtuBookmarkData(
            bookId = bookId.value.value,
            scrollX = null,
            scrollY = null,
            exploredCharCount = exploredCharCount,
            progress = totalProgress,
            lastBookmarkModified = Clock.System.now().toEpochMilliseconds(),
            chapterIndex = chapterIndex,
            chapterReference = requireNotNull(data.manifest.readingOrder[chapterIndex].href),
        )
    }

    private suspend fun putBookmark(bookmark: TtuBookmarkData) {
        val epubData = epubLoadTask.await()

        val manifestIndex = epubData.manifest.readingOrder.indexOfFirst { it.href == bookmark.chapterReference }
        if (manifestIndex == -1) return
        val manifestLink = epubData.manifest.readingOrder[manifestIndex]
        val type = manifestLink.type ?: return
        val epubSection = epubData.sections.find { it.reference == bookmark.chapterReference } ?: return

        val beforeText = bookmark.exploredCharCount
            ?.let { getBeforeTextForCharCount(epubData, epubSection, it) }

        val chapterProgressPercentage = bookmark.exploredCharCount
            ?.let {
                if (epubSection.characters == 0L) 0f
                else ((it - epubSection.startCharacter).toDouble() / epubSection.characters).toFloat()
            } ?: 0f

        val chapterHref = epubResourceName(bookmark.chapterReference)
        val matchingPositions = epubData.positions.positions.filter { it.href == chapterHref }
        val before = matchingPositions
            .filter { it.locations?.progression != null && it.locations?.position != null }
            .filter { it.locations?.progression!! <= chapterProgressPercentage }
            .maxByOrNull { it.locations?.position!! }
        val after = matchingPositions
            .filter { it.locations?.progression != null && it.locations?.position != null }
            .filter { it.locations?.progression!! > chapterProgressPercentage }
            .minByOrNull { it.locations?.position!! }

        if (before == null || (after != null && before.locations?.position!! > after.locations?.position!!)) return

        val newProgression = R2Progression(
            modified = Instant.fromEpochMilliseconds(bookmark.lastBookmarkModified),
            device = R2Device("unused", "Komelia"),
            locator = R2Locator(
                href = epubResourceName(bookmark.chapterReference),
                type = type,
                title = manifestLink.title,
                locations = R2Location(
                    fragment = emptyList(),
                    position = before.locations?.position,
                    progression = if (after == null) before.locations?.progression else chapterProgressPercentage,
                    totalProgression = bookmark.exploredCharCount
                        ?.let { it.toDouble() / epubData.characterCount }?.toFloat()
                ),
                text = beforeText?.let { R2LocatorText(before = it) },
            )
        )
        bookApi.updateReadiumProgression(bookId.value, newProgression)
    }

    private fun getBeforeTextForCharCount(
        epubData: TtuEpubData,
        epubSection: TtuSection,
        exploredCharCount: Long
    ): String? {
        val elem = epubData.element.getElementById(epubSection.reference) ?: return null
        val charCount = exploredCharCount - epubSection.startCharacter
        val textNode = getTextNodeForCharCount(elem, charCount) ?: return null

        return textNode.text()
    }

    data class Chapter(
        val href: String,
        val data: String,
    )

    private suspend fun generateEpubHtml(bookId: KomgaBookId): TtuEpubData = kotlinx.coroutines.coroutineScope {
        val manifest = bookApi.getWebPubManifest(bookId)
        val positions = bookApi.getReadiumPositions(bookId)
        val sectionData: MutableList<TtuSection> = mutableListOf()
        val result = Element("div")
        var currentCharCount = 0L
        var currentMainChapterIndex: Int? = null
        val images = mutableListOf<Url>()

        val tocEntries: Map<String, String> = flattenToc(manifest.toc)
        val chapters = manifest.readingOrder
            .mapNotNull { it.href }
            .map { href ->
                async {
                    Chapter(href, proxyResourceRequest(bookApi, href, serverUrl).data.decodeToString())
                }
            }

        for (deferredChapter in chapters) {
            val chapter = deferredChapter.await()
            val chapterDocument = Ksoup.parse(chapter.data)
            if (platformType == WEB_KOMF) {
                addCrossOriginToElements(chapterDocument)
            }

            val chapterBody = chapterDocument.body()
            if (chapterBody.children().isEmpty()) {
                error("Unable to find valid body content while parsing EPUB")
            }
            val htmlClass = chapterDocument.selectFirst("html")?.className() ?: ""
            val chapterBodyId = chapterBody.id().ifBlank { null }
            val chapterBodyClass = chapterBody.className()

            images.addAll(scanAndReplaceImagePaths(manifest, Url(chapter.href), chapterBody))

            val childBodyDiv = Element("div")
            childBodyDiv.addClass("ttu-book-body-wrapper $chapterBodyClass")
            chapterBodyId?.let { childBodyDiv.id(it) }
            childBodyDiv.html(chapterBody.html())

            val childHtmlDiv = Element("div")
            childHtmlDiv.addClass("ttu-book-html-wrapper $htmlClass")
            childHtmlDiv.appendChild(childBodyDiv)

            val childWrapperDiv = Element("div")
            childWrapperDiv.id(chapter.href)
            childWrapperDiv.appendChild(childHtmlDiv)

            result.appendChild(childWrapperDiv)

            val chapterCharCount = charCountForElement(childWrapperDiv)
            val normalizedChapterHref = normalizeHref(chapter.href)
            val tocTitle = tocEntries[normalizedChapterHref]
            if (tocTitle != null) {
                val startCharacter = currentMainChapterIndex
                    ?.let { sectionData[it].startCharacter + sectionData[it].characters }
                    ?: 0L

                sectionData.add(
                    TtuSection(
                        reference = chapter.href,
                        charactersWeight = chapterCharCount,
                        label = tocTitle,
                        startCharacter = startCharacter,
                        characters = chapterCharCount,
                        parentChapter = null
                    )
                )
                currentMainChapterIndex = sectionData.size - 1
            } else {
                if (currentMainChapterIndex != null) {
                    val mainChapter = sectionData[currentMainChapterIndex]
                    sectionData[currentMainChapterIndex] = mainChapter.copy(
                        characters = mainChapter.characters + chapterCharCount
                    )
                    sectionData.add(
                        TtuSection(
                            reference = chapter.href,
                            charactersWeight = chapterCharCount,
                            startCharacter = currentCharCount,
                            characters = chapterCharCount,
                            parentChapter = mainChapter.reference,
                            label = null,
                        )
                    )
                } else {
                    sectionData.add(
                        TtuSection(
                            reference = chapter.href,
                            charactersWeight = chapterCharCount,
                            startCharacter = currentCharCount,
                            characters = chapterCharCount,
                            parentChapter = null,
                            label = getString(Res.string.reader_epub_preface),
                        )
                    )
                    currentMainChapterIndex = sectionData.size - 1
                }
            }

            currentCharCount += chapterCharCount
        }

        val combinedDirtyStyleString = manifest.resources
            .filter { it.type == "text/css" }
            .mapNotNull { res ->
                res.href?.let { href ->
                    val css = proxyResourceRequest(bookApi, href, serverUrl).data.decodeToString()
                    resolveStylesheetUrls(css, href)
                }
            }
            .joinToString("\n")

        TtuEpubData(
            element = result,
            stylesheet = combinedDirtyStyleString,
            characterCount = currentCharCount,
            sections = sectionData,
            images = images,
            manifest = manifest,
            positions = positions
        )
    }

    private val whitespaceRegex = "\\R|\\s".toRegex()
    private fun String.removeWhitespacesAndLineBreaks() = this.replace(whitespaceRegex, "")

    private fun charCountForElementBeforeText(elem: Element, beforeText: String): Long {
        var acc = 0L
        for (node in getTextOrGaijiNodes(elem)) {
            if (node is TextNode) {
                val nodeText = node.text()
                val indexOfText = nodeText.indexOf(beforeText)
                if (indexOfText != -1) {
                    acc += if (indexOfText + beforeText.length < nodeText.length)
                        nodeText.substring(0, indexOfText + beforeText.length)
                            .removeWhitespacesAndLineBreaks()
                            .let { codepointsCount(it) }
                    else codepointsCount(nodeText.removeWhitespacesAndLineBreaks())

                    return acc
                } else {
                    acc += codepointsCount(nodeText.removeWhitespacesAndLineBreaks())
                }

            } else if (isNodeGaiji(node)) {
                acc += 1
            }
        }

        return 0
    }

    private fun charCountForElement(elem: Element): Long {
        return getTextOrGaijiNodes(elem).fold(0L) { acc, node ->
            when {
                node is TextNode -> acc + codepointsCount(node.text().removeWhitespacesAndLineBreaks())
                isNodeGaiji(node) -> acc + 1
                else -> acc
            }
        }
    }

    private fun getTextNodeForCharCount(elem: Element, targetCharCount: Long): TextNode? {
        var charAcc = 0L
        getTextOrGaijiNodes(elem).forEach { node ->
            if (node is TextNode) {
                charAcc += codepointsCount(node.text().removeWhitespacesAndLineBreaks())
                if (charAcc >= targetCharCount) return node
            } else if (isNodeGaiji(node)) {
                charAcc += 1
            }
        }

        return null
    }

    private fun getTextOrGaijiNodes(node: Node): List<Node> {
        if (node.childNodeSize() == 0 || !isValidParagraph(node)) {
            return emptyList()
        }

        return node.childNodes().flatMap { childNode ->
            when {
                childNode is TextNode && !childNode.isBlank() -> listOf(childNode)
                isNodeGaiji(childNode) && isValidParagraph(childNode) -> listOf(childNode)
                else -> getTextOrGaijiNodes(childNode)
            }
        }
    }

    private fun isValidParagraph(node: Node) = when {
        node !is Element -> true
        node.normalName() == "rt" -> false
        node.hasAttr("aria-hidden") || node.hasAttr("hidden") -> false
        else -> true
    }

    private fun isNodeGaiji(node: Node): Boolean {
        return if (node !is Element || node.tag().normalName() != "img") false
        else isElementGaiji(node)
    }

    private fun isElementGaiji(el: Element): Boolean {
        return el.classNames().any { it.contains("gaiji") }
    }

    private fun addCrossOriginToElements(body: Element) {
        buildList {
            addAll(body.getElementsByTag("link"))
            addAll(body.getElementsByTag("img"))
            addAll(body.getElementsByTag("image"))
        }.forEach { it.attr("crossorigin", "use-credentials") }
    }

    private fun scanAndReplaceImagePaths(
        manifest: WPPublication,
        baseUrl: Url,
        body: Element,
    ): List<Url> {

        val processedImageUrls = mutableListOf<Url>()
        val images = body.getElementsByTag("img").toMutableList()
        images.addAll(body.getElementsByTag("image").toMutableList())

        for (resource in manifest.resources) {
            val resourceHref = resource.href ?: continue

            val type = resource.type ?: continue
            if (!type.startsWith("image")) continue

            val iter = images.iterator()
            while (iter.hasNext()) {
                val image = iter.next()
                val srcAttr = when (image.tag().normalName()) {
                    "img" -> "src"
                    "image" -> if (image.hasAttr("xlink:href")) "xlink:href" else "href"
                    else -> error("unexpected image tag ${image.tag().name()}")
                }
                val imageUri = image.attr(srcAttr).ifBlank { null } ?: continue
                val imageAbsoluteUrl = baseUrl.resolve(imageUri)
                val resourceUrl = Url(resourceHref)
                if (imageAbsoluteUrl == resourceUrl) {
                    image.attr(srcAttr, resourceUrl.toString())
                    if (!image.classNames().contains("gaiji")) {
                        processedImageUrls.add(resourceUrl)
                    }
                }
            }
        }

        return processedImageUrls
    }

    private fun flattenToc(entries: List<WPLink>): Map<String, String> {
        val flattened = mutableMapOf<String, String>()

        for (entry in entries) {
            if (entry.children.isNotEmpty()) {
                flattened.putAll(flattenToc(entry.children))
            }
            entry.href?.let {
                flattened[normalizeHref(it)] = requireNotNull(entry.title)
            }
        }
        return flattened
    }

    private fun normalizeHref(href: String): String {
        return URLBuilder(href).apply { fragment = "" }.buildString()
    }

    data class TtuEpubData(
        val element: Element,
        val stylesheet: String,
        val characterCount: Long,
        val sections: List<TtuSection>,
        val images: List<Url>,
        val manifest: WPPublication,
        val positions: R2Positions,
    )

    @Serializable
    data class TtuSection(
        val reference: String,
        val charactersWeight: Long,
        val startCharacter: Long,
        val characters: Long,
        val label: String?,
        val parentChapter: String? = null
    )

    @Serializable
    data class TtuBookData(
        val id: String,
        val title: String,
        val styleSheet: String,
        val elementHtml: String,
        val imageUrls: List<String>,
        val coverImage: String?,
        val hasThumb: Boolean,
        val characters: Long,
        val sections: List<TtuSection>?,
        val toc: List<TtuTocEntry>,
        val lastBookModified: Long,
        val lastBookOpen: Long
    )

    @Serializable
    data class TtuBookmarkData(
        val bookId: String,
        val progress: Double?,
        val exploredCharCount: Long? = null,
        val scrollX: Float? = null,
        val scrollY: Float? = null,
        val lastBookmarkModified: Long,
        val chapterIndex: Int,
        val chapterReference: String,
        val initialChapterHref: String? = null,
    )
}
