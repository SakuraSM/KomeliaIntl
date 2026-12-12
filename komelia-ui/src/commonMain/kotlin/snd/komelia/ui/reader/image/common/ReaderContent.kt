package snd.komelia.ui.reader.image.common

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType.Companion.KeyUp
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_type_continuous
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_type_paged
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_type_panels
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.rememberResourceEnvironment
import snd.komelia.AppNotification
import snd.komelia.settings.model.ReaderType.CONTINUOUS
import snd.komelia.settings.model.ReaderType.PAGED
import snd.komelia.settings.model.ReaderType.PANELS
import snd.komelia.ui.LocalNotifications
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalWindowState
import snd.komelia.ui.common.components.GlassBackdropScope
import snd.komelia.ui.common.components.glassBackdrop
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.platform.BackPressHandler
import snd.komelia.ui.platform.PlatformType.MOBILE
import snd.komelia.ui.reader.ReaderDisplayEffect
import snd.komelia.ui.reader.ReaderJumpUndoPill
import snd.komelia.ui.reader.ReaderMicroStatusBar
import snd.komelia.ui.reader.image.ReaderState
import snd.komelia.ui.reader.image.PageShareAction
import snd.komelia.ui.reader.image.ScreenScaleState
import snd.komelia.ui.reader.rememberReaderDeviceStatus
import snd.komelia.ui.reader.image.continuous.ContinuousReaderContent
import snd.komelia.ui.reader.image.continuous.ContinuousReaderState
import snd.komelia.ui.reader.image.paged.PagedReaderContent
import snd.komelia.ui.reader.image.paged.PagedReaderState
import snd.komelia.ui.reader.image.panels.PanelsReaderContent
import snd.komelia.ui.reader.image.panels.PanelsReaderState
import snd.komelia.ui.reader.image.settings.SettingsOverlay
import snd.komelia.ui.reader.image.settings.usesImageReaderSideMenu
import snd.komelia.ui.LocalWindowWidth
import snd.komelia.ui.settings.imagereader.onnxruntime.OnnxRuntimeSettingsState
import snd.komelia.ui.strings.AppStrings

@Composable
fun ReaderContent(
    lastModeHint: androidx.compose.runtime.MutableState<String?>,
    commonReaderState: ReaderState,
    pagedReaderState: PagedReaderState,
    continuousReaderState: ContinuousReaderState,
    panelsReaderState: PanelsReaderState?,
    onnxRuntimeSettingsState: OnnxRuntimeSettingsState?,
    screenScaleState: ScreenScaleState,

    isColorCorrectionActive: Boolean,
    onColorCorrectionClick: () -> Unit,
    onExit: () -> Unit,
    pageShareAction: PageShareAction? = null,
    modeHintPreference: snd.komelia.ui.settings.imagereader.ReaderModeHintPreference? = null,
    modeActions: snd.komelia.ui.reader.image.settings.ReaderModeActions? = null,
) {
    val mac = LocalMacOS.current
    var showHelpDialog by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var settingsDialogOpen by remember { mutableStateOf(false) }
    var progressInteracting by remember { mutableStateOf(false) }
    val persistentSideMenu = !mac && usesImageReaderSideMenu(LocalWindowWidth.current, LocalPlatform.current)
    val holdControls = persistentSideMenu || settingsDialogOpen || progressInteracting || pageShareAction?.isSharing == true
    val controlsTimeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = 4_000, containsIcons = true, containsText = true, containsControls = true,
    ) ?: 4_000L
    LaunchedEffect(showSettingsMenu, holdControls, controlsTimeout) {
        if (showSettingsMenu && !holdControls) {
            delay(controlsTimeout)
            showSettingsMenu = false
        }
    }
    val windowState = LocalWindowState.current
    val keepScreenOn = commonReaderState.readerKeepScreenOn.collectAsState().value
    val screenBrightness = commonReaderState.readerScreenBrightness.collectAsState().value
    val statusBarEnabled = commonReaderState.readerStatusBarEnabled.collectAsState().value
    val jumpReturnPage = commonReaderState.jumpReturnPage.collectAsState().value
    val booksState = commonReaderState.booksState.collectAsState().value
    val currentPage = commonReaderState.readProgressPage.collectAsState().value
    val totalPages = booksState?.currentBook?.media?.pagesCount ?: 0

    ReaderDisplayEffect(
        windowState = windowState,
        keepScreenOn = keepScreenOn,
        screenBrightness = screenBrightness,
    )
    LaunchedEffect(currentPage) {
        commonReaderState.onPageObservedForJumpHistory(currentPage)
    }
    val deviceStatus = rememberReaderDeviceStatus(
        windowState = windowState,
        enabled = statusBarEnabled && !showSettingsMenu,
    )

    if (LocalPlatform.current == MOBILE) {
        ReaderSystemBarsEffect(windowState, showSettingsMenu)
    }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        screenScaleState.composeScope = coroutineScope
    }
    val density = LocalDensity.current
    LaunchedEffect(density) {
        commonReaderState.pixelDensity.value = density
    }
    ReaderTypeNotification(commonReaderState, pagedReaderState, continuousReaderState, panelsReaderState, lastModeHint)

    val topLevelFocus = remember { FocusRequester() }
    val volumeKeysNavigation = commonReaderState.volumeKeysNavigation.collectAsState().value
    val areaSize = screenScaleState.areaSize.collectAsState()
    var hasFocus by remember { mutableStateOf(false) }

    val isMobile = LocalPlatform.current == MOBILE
    BackPressHandler {
        val isPdf = commonReaderState.booksState.value?.currentBook?.media?.mediaProfile == snd.komga.client.book.MediaProfile.PDF
        when (readerBackAction(isMobile && isPdf, showSettingsMenu)) {
            ReaderBackAction.ShowControls -> showSettingsMenu = true
            ReaderBackAction.HideControls -> showSettingsMenu = false
            ReaderBackAction.Exit -> onExit()
        }
    }
    GlassBackdropScope {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (mac) Modifier else Modifier.onSizeChanged { screenScaleState.setAreaSize(it) })
                .focusable()
                .focusRequester(topLevelFocus)
                .onFocusChanged { hasFocus = it.hasFocus }
                .onKeyEvent { event ->
                    if (event.type != KeyUp) return@onKeyEvent false

                    var consumed = true
                    when (event.key) {
                        Key.M -> showSettingsMenu = !showSettingsMenu
                        Key.Escape -> showSettingsMenu = false
                        Key.H -> showHelpDialog = true
                        Key.DirectionLeft -> if (event.isAltPressed) onExit() else consumed = false
                        Key.U -> commonReaderState.onStretchToFitCycle()
                        Key.C -> if (event.isAltPressed) commonReaderState.onColorCorrectionDisable() else consumed = false
                        else -> consumed = false
                    }
                    consumed
                }
        ) {
            Box(Modifier.fillMaxSize().then(if (mac) Modifier.padding(top = 48.dp, bottom = 68.dp)
                .onSizeChanged { screenScaleState.setAreaSize(it) } else Modifier).glassBackdrop(active = showSettingsMenu)) {
                if (areaSize.value == IntSize.Zero) LoadingMaxSizeIndicator()
                else when (commonReaderState.readerType.collectAsState().value) {
                    PAGED -> {
                        PagedReaderContent(
                            showHelpDialog = showHelpDialog,
                            onShowHelpDialogChange = { showHelpDialog = it },
                            showSettingsMenu = showSettingsMenu,
                            onShowSettingsMenuChange = { showSettingsMenu = it },
                            screenScaleState = screenScaleState,
                            pagedReaderState = pagedReaderState,
                            volumeKeysNavigation = volumeKeysNavigation
                        )
                    }

                    CONTINUOUS -> {
                        ContinuousReaderContent(
                            showHelpDialog = showHelpDialog,
                            onShowHelpDialogChange = { showHelpDialog = it },
                            showSettingsMenu = showSettingsMenu,
                            onShowSettingsMenuChange = { showSettingsMenu = it },
                            screenScaleState = screenScaleState,
                            continuousReaderState = continuousReaderState,
                            volumeKeysNavigation = volumeKeysNavigation
                        )
                    }

                    PANELS -> {
                        check(panelsReaderState != null)
                        PanelsReaderContent(
                            showHelpDialog = showHelpDialog,
                            onShowHelpDialogChange = { showHelpDialog = it },
                            showSettingsMenu = showSettingsMenu,
                            onShowSettingsMenuChange = { showSettingsMenu = it },
                            screenScaleState = screenScaleState,
                            panelsReaderState = panelsReaderState,
                            volumeKeysNavigation = volumeKeysNavigation
                        )
                    }

                }

            }
            ReaderMicroStatusBar(
                enabled = statusBarEnabled,
                controlsVisible = showSettingsMenu,
                bookTitle = booksState?.currentBook?.metadata?.title,
                currentPage = currentPage,
                totalPages = totalPages,
                deviceStatus = deviceStatus,
            )

            if (areaSize.value != IntSize.Zero) SettingsOverlay(
                show = showSettingsMenu,
                commonReaderState = commonReaderState,
                pagedReaderState = pagedReaderState,
                continuousReaderState = continuousReaderState,
                panelsReaderState = panelsReaderState,
                onnxRuntimeSettingsState = onnxRuntimeSettingsState,
                screenScaleState = screenScaleState,
                isColorCorrectionsActive = isColorCorrectionActive,
                onColorCorrectionClick = onColorCorrectionClick,
                onBackPress = onExit,
                ohShowHelpDialogChange = { showHelpDialog = it },
                onSettingsDialogVisibilityChange = { settingsDialogOpen = it },
                onProgressInteractionChange = { progressInteracting = it },
                pageShareAction = pageShareAction,
                modeHintPreference = modeHintPreference,
                modeActions = modeActions,
            )

            if (!settingsDialogOpen) {
                ReaderJumpUndoPill(
                    returnPage = jumpReturnPage,
                    onReturn = {
                        val targetPage = commonReaderState.consumeJumpReturnPage() ?: return@ReaderJumpUndoPill
                        when (commonReaderState.readerType.value) {
                            PAGED -> {
                                val spreads = pagedReaderState.pageSpreads.value
                                val spreadIndex = spreads.indexOfFirst { spread ->
                                    spread.any { it.pageNumber == targetPage }
                                }.takeIf { it >= 0 } ?: (targetPage - 1).coerceIn(0, (spreads.size - 1).coerceAtLeast(0))
                                pagedReaderState.onPageChange(spreadIndex)
                            }
                            PANELS -> {
                                val pages = panelsReaderState?.pageMetadata?.value.orEmpty()
                                val pageIndex = (targetPage - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                                panelsReaderState?.onPageChange(pageIndex)
                            }
                            CONTINUOUS -> {
                                coroutineScope.launch { continuousReaderState.scrollToBookPage(targetPage) }
                            }
                        }
                    },
                    onDismiss = commonReaderState::dismissJumpReturn,
                    modifier = Modifier.padding(bottom = if (showSettingsMenu) 84.dp else 40.dp),
                )
            }

            EInkFlashOverlay(
                enabled = commonReaderState.flashOnPageChange.collectAsState().value,
                pageChangeFlow = commonReaderState.pageChangeFlow,
                flashEveryNPages = commonReaderState.flashEveryNPages.collectAsState().value,
                flashWith = commonReaderState.flashWith.collectAsState().value,
                flashDuration = commonReaderState.flashDuration.collectAsState().value
            )
        }
        ReaderKeyboardFocusEffect(areaSize.value != IntSize.Zero, hasFocus, topLevelFocus)
    }
}

@Composable
fun ReaderControlsOverlay(
    readingDirection: LayoutDirection,
    onNexPageClick: suspend () -> Unit,
    onPrevPageClick: suspend () -> Unit,
    isSettingsMenuOpen: Boolean,
    onSettingsMenuToggle: () -> Unit,
    contentAreaSize: IntSize,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val leftAction = {
        if (isSettingsMenuOpen) onSettingsMenuToggle()
        else if (readingDirection == LayoutDirection.Ltr) coroutineScope.launch { onPrevPageClick() }
        else coroutineScope.launch { onNexPageClick() }
    }
    val centerAction = { onSettingsMenuToggle() }
    val rightAction = {
        if (isSettingsMenuOpen) onSettingsMenuToggle()
        else if (readingDirection == LayoutDirection.Ltr) coroutineScope.launch { onNexPageClick() }
        else coroutineScope.launch { onPrevPageClick() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusable()
            .pointerInput(
                contentAreaSize,
                readingDirection,
                onSettingsMenuToggle,
                isSettingsMenuOpen
            ) {
                detectTapGestures { offset ->
                    val actionWidth = contentAreaSize.width.toFloat() / 3
                    when (offset.x) {
                        in 0f..<actionWidth -> leftAction()
                        in actionWidth..actionWidth * 2 -> centerAction()
                        else -> rightAction()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun ReaderTypeNotification(
    commonReaderState: ReaderState,
    pagedReaderState: PagedReaderState,
    continuousReaderState: ContinuousReaderState,
    panelsReaderState: PanelsReaderState?,
    lastModeHint: androidx.compose.runtime.MutableState<String?>,
) {
    val notifications = LocalNotifications.current
    val environment = rememberResourceEnvironment()

    val readerType = commonReaderState.readerType.collectAsState().value
    val initializedType = commonReaderState.initializedReaderType.collectAsState().value
    val requestId = commonReaderState.modeHintRequest.collectAsState().value
    val direction = when (readerType) {
        PAGED -> pagedReaderState.readingDirection.collectAsState().value.let {
            it.name to AppStrings.forReadingDirection(it)
        }
        CONTINUOUS -> continuousReaderState.readingDirection.collectAsState().value.let {
            it.name to AppStrings.forReadingDirection(it)
        }
        PANELS -> panelsReaderState?.readingDirection?.collectAsState()?.value?.let {
            it.name to AppStrings.forReadingDirection(it)
        }
    }
    ReaderModeHintEffect(
        ready = initializedType == readerType,
        requestId = requestId,
        signature = direction?.first?.let { readerModeHintSignature(readerType, it) },
        lastHint = lastModeHint,
        consumeHint = commonReaderState::consumeModeHint,
        onFailure = notifications::addErrorNotification,
    ) {
        val typeLabel = when (readerType) {
            PAGED -> Res.string.reader_type_paged
            PANELS -> Res.string.reader_type_panels
            CONTINUOUS -> Res.string.reader_type_continuous
        }
        val directionLabel = direction?.second ?: return@ReaderModeHintEffect
        val message = getString(environment, typeLabel) + "\n" + getString(environment, directionLabel)
        notifications.add(AppNotification.Normal(message))
    }
}
