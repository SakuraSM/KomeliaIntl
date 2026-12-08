package snd.komelia.ui.reader.image.settings

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection.Ltr
import androidx.compose.ui.unit.LayoutDirection.Rtl
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_page_display_size
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_page_number
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_page_original_size
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import snd.komelia.image.ReaderImage
import snd.komelia.settings.model.ContinuousReadingDirection
import snd.komelia.settings.model.PagedReadingDirection
import snd.komelia.settings.model.ReaderType.CONTINUOUS
import snd.komelia.settings.model.ReaderType.PAGED
import snd.komelia.settings.model.ReaderType.PANELS
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.LocalWindowState
import snd.komelia.ui.LocalWindowWidth
import snd.komelia.ui.reader.ReaderImmersionControls
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.PlatformType.DESKTOP
import snd.komelia.ui.platform.WindowSizeClass
import snd.komelia.ui.platform.WindowSizeClass.COMPACT
import snd.komelia.ui.platform.WindowSizeClass.MEDIUM
import snd.komelia.ui.reader.image.PageMetadata
import snd.komelia.ui.reader.image.ReaderState
import snd.komelia.ui.reader.image.PageShareAction
import snd.komelia.ui.reader.image.ScreenScaleState
import snd.komelia.ui.reader.image.common.PageSpreadProgressSlider
import snd.komelia.ui.reader.image.common.ProgressSlider
import snd.komelia.ui.reader.image.continuous.ContinuousReaderState
import snd.komelia.ui.reader.image.paged.PagedReaderState
import snd.komelia.ui.reader.image.panels.PanelsReaderState
import snd.komelia.ui.settings.imagereader.onnxruntime.OnnxRuntimeSettingsState
import snd.komelia.ui.common.components.LocalSurfaceAppearance
import snd.komelia.settings.model.AppSurfaceStyle

internal fun usesImageReaderSideMenu(width: WindowSizeClass, platform: PlatformType): Boolean =
    platform == DESKTOP || (width != COMPACT && width != MEDIUM)

@Composable
fun BoxScope.SettingsOverlay(
    show: Boolean,
    commonReaderState: ReaderState,
    pagedReaderState: PagedReaderState,
    continuousReaderState: ContinuousReaderState,
    panelsReaderState: PanelsReaderState?,
    onnxRuntimeSettingsState: OnnxRuntimeSettingsState?,
    screenScaleState: ScreenScaleState,
    isColorCorrectionsActive: Boolean,
    onColorCorrectionClick: () -> Unit,
    onBackPress: () -> Unit,
    ohShowHelpDialogChange: (Boolean) -> Unit,
    onSettingsDialogVisibilityChange: (Boolean) -> Unit,
    onProgressInteractionChange: (Boolean) -> Unit = {},
    pageShareAction: PageShareAction? = null,
    modeHintPreference: snd.komelia.ui.settings.imagereader.ReaderModeHintPreference? = null,
    modeActions: ReaderModeActions? = null,
) {
    if (!show) return
    val windowWidth = LocalWindowWidth.current
    val platform = LocalPlatform.current
    val mac = LocalMacOS.current
    val useSideMenu = usesImageReaderSideMenu(windowWidth, platform)
    DisposableEffect(useSideMenu, mac) {
        onDispose { onSettingsDialogVisibilityChange(false) }
    }
    var macSettingsOpen by remember { mutableStateOf(false) }
    var macPagePickerOpen by remember { mutableStateOf(false) }
    val onMacSettingsVisibilityChange: (Boolean) -> Unit = {
        macSettingsOpen = it
        onSettingsDialogVisibilityChange(macSettingsOpen || macPagePickerOpen)
    }
    val onMacPagePickerVisibilityChange: (Boolean) -> Unit = {
        macPagePickerOpen = it
        onSettingsDialogVisibilityChange(macSettingsOpen || macPagePickerOpen)
    }
    val book = commonReaderState.booksState.collectAsState().value?.currentBook
    val readerType = commonReaderState.readerType.collectAsState().value
    val coroutineScope = rememberCoroutineScope()
    val zoom = screenScaleState.zoom.collectAsState().value
    val availableUpsamplingModes = commonReaderState.availableUpsamplingModes
    val upsamplingMode = commonReaderState.upsamplingMode.collectAsState().value
    val availableDownsamplingKernels = commonReaderState.availableDownsamplingKernels
    val downsamplingKernel = commonReaderState.downsamplingKernel.collectAsState().value
    val linearLightDownsampling = commonReaderState.linearLightDownsampling.collectAsState().value
    val stretchToFit = commonReaderState.imageStretchToFit.collectAsState().value
    val cropBorders = commonReaderState.cropBorders.collectAsState().value
    val flashEnabled = commonReaderState.flashOnPageChange.collectAsState().value
    val flashDuration = commonReaderState.flashDuration.collectAsState().value
    val flashEveryNPages = commonReaderState.flashEveryNPages.collectAsState().value
    val flashWith = commonReaderState.flashWith.collectAsState().value
    val windowState = LocalWindowState.current
    val keepScreenOn = commonReaderState.readerKeepScreenOn.collectAsState().value
    val screenBrightness = commonReaderState.readerScreenBrightness.collectAsState().value
    val statusBarEnabled = commonReaderState.readerStatusBarEnabled.collectAsState().value
    val immersionContent: @Composable () -> Unit = {
        ReaderImmersionControls(
            windowState = windowState,
            keepScreenOn = keepScreenOn,
            onKeepScreenOnChange = commonReaderState::onReaderKeepScreenOnChange,
            screenBrightness = screenBrightness,
            onScreenBrightnessChange = commonReaderState::onReaderScreenBrightnessChange,
            statusBarEnabled = statusBarEnabled,
            onStatusBarEnabledChange = commonReaderState::onReaderStatusBarEnabledChange,
        )
    }
    var sliderAnchorPage by remember { mutableStateOf<Int?>(null) }
    val handleProgressInteraction: (Boolean) -> Unit = { interacting ->
        if (interacting) {
            if (sliderAnchorPage == null) sliderAnchorPage = commonReaderState.readProgressPage.value
        } else {
            sliderAnchorPage = null
        }
        onProgressInteractionChange(interacting)
    }
    val recordJumpToPage: (Int) -> Unit = { targetPage ->
        val fromPage = sliderAnchorPage ?: commonReaderState.readProgressPage.value
        commonReaderState.recordProgressJump(fromPage, targetPage)
    }

    if (!useSideMenu) {
        BottomSheetSettingsOverlay(
            book = book,
            modeHintPreference = modeHintPreference,
            volumeKeys = commonReaderState.volumeKeysNavigation.collectAsState().value,
            onVolumeKeysChange = commonReaderState::onVolumeKeysNavigationChange,
            onPagedModeChoice = modeActions?.selectPagedLayout,
            readerType = readerType,
            onReaderTypeChange = modeActions?.selectType ?: { type -> commonReaderState.onReaderTypeChange(type) },
            isColorCorrectionsActive = isColorCorrectionsActive,
            onColorCorrectionClick = onColorCorrectionClick,
            availableUpsamplingModes = availableUpsamplingModes,
            upsamplingMode = upsamplingMode,
            onUpsamplingModeChange = commonReaderState::onUpsamplingModeChange,
            availableDownsamplingKernels = availableDownsamplingKernels,
            downsamplingKernel = downsamplingKernel,
            onDownsamplingKernelChange = commonReaderState::onDownsamplingKernelChange,
            linearLightDownsampling = linearLightDownsampling,
            onLinearLightDownsamplingChange = commonReaderState::onLinearLightDownsamplingChange,
            stretchToFit = stretchToFit,
            onStretchToFitChange = commonReaderState::onStretchToFitChange,
            cropBorders = cropBorders,
            onCropBordersChange = commonReaderState::onCropBordersChange,
            zoom = zoom,
            pagedReaderState = pagedReaderState,
            continuousReaderState = continuousReaderState,
            panelsReaderState = panelsReaderState,

            flashEnabled = flashEnabled,
            onFlashEnabledChange = commonReaderState::onFlashEnabledChange,
            flashDuration = flashDuration,
            onFlashDurationChange = commonReaderState::onFlashDurationChange,
            flashEveryNPages = flashEveryNPages,
            onFlashEveryNPagesChange = commonReaderState::onFlashEveryNPagesChange,
            flashWith = flashWith,
            onFlashWithChange = commonReaderState::onFlashWithChange,

            onBackPress = onBackPress,
            onSettingsDialogVisibilityChange = if (mac) onMacSettingsVisibilityChange else onSettingsDialogVisibilityChange,
            pageShareAction = pageShareAction,
            immersionContent = immersionContent,
        )
    } else {
        SettingsSideMenuOverlay(
            book = book,
            modeHintPreference = modeHintPreference,
            volumeKeys = commonReaderState.volumeKeysNavigation.collectAsState().value,
            onVolumeKeysChange = commonReaderState::onVolumeKeysNavigationChange,
            readerType = readerType,
            onReaderTypeChange = modeActions?.selectType ?: { type -> commonReaderState.onReaderTypeChange(type) },
            isColorCorrectionsActive = isColorCorrectionsActive,
            onColorCorrectionClick = onColorCorrectionClick,
            pageShareAction = pageShareAction,
            availableUpsamplingModes = availableUpsamplingModes,
            upsamplingMode = upsamplingMode,
            onUpsamplingModeChange = commonReaderState::onUpsamplingModeChange,
            availableDownsamplingKernels = availableDownsamplingKernels,
            downsamplingKernel = downsamplingKernel,
            onDownsamplingKernelChange = commonReaderState::onDownsamplingKernelChange,
            linearLightDownsampling = linearLightDownsampling,
            onLinearLightDownsamplingChange = commonReaderState::onLinearLightDownsamplingChange,
            stretchToFit = stretchToFit,
            onStretchToFitChange = commonReaderState::onStretchToFitChange,
            cropBorders = cropBorders,
            onCropBordersChange = commonReaderState::onCropBordersChange,
            zoom = zoom,
            showImageSettings = commonReaderState.expandImageSettings.collectAsState().value,
            onShowImageSettingsChange = { commonReaderState.expandImageSettings.value = it },

            flashEnabled = flashEnabled,
            onFlashEnabledChange = commonReaderState::onFlashEnabledChange,
            flashDuration = flashDuration,
            onFlashDurationChange = commonReaderState::onFlashDurationChange,
            flashEveryNPages = flashEveryNPages,
            onFlashEveryNPagesChange = commonReaderState::onFlashEveryNPagesChange,
            flashWith = flashWith,
            onFlashWithChange = commonReaderState::onFlashWithChange,

            pagedReaderState = pagedReaderState,
            continuousReaderState = continuousReaderState,
            panelsReaderState = panelsReaderState,
            onnxRuntimeSettingsState = onnxRuntimeSettingsState,

            onBackPress = onBackPress,
            onShowHelpMenu = { ohShowHelpDialogChange(true) },
            onSettingsDialogVisibilityChange = if (mac) onMacSettingsVisibilityChange else onSettingsDialogVisibilityChange,
            immersionContent = immersionContent,
        )
    }
    val showBadge = (windowWidth == COMPACT || windowWidth == MEDIUM) && platform != DESKTOP &&
        LocalSurfaceAppearance.current.style == AppSurfaceStyle.LIQUID_GLASS
    val badgeModifier = Modifier.align(Alignment.TopEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        .padding(top=58.dp*LocalDensity.current.fontScale.coerceAtLeast(1f),end=12.dp)
    when (readerType) {
        PAGED -> {
            val readingDirection = pagedReaderState.readingDirection.collectAsState().value
            val layoutDirection = remember(readingDirection) {
                when (readingDirection) {
                    PagedReadingDirection.LEFT_TO_RIGHT -> Ltr
                    PagedReadingDirection.RIGHT_TO_LEFT -> Rtl
                }
            }
            val spreads = pagedReaderState.pageSpreads.collectAsState().value
            val spreadIndex = pagedReaderState.currentSpreadIndex.collectAsState().value
            PageSpreadProgressSlider(
                pageSpreads = spreads,
                currentSpreadIndex = spreadIndex,
                onPageNumberChange = { targetSpreadIndex ->
                    val targetPage = spreads.getOrNull(targetSpreadIndex)?.firstOrNull()?.pageNumber ?: (targetSpreadIndex + 1)
                    recordJumpToPage(targetPage)
                    pagedReaderState.onPageChange(targetSpreadIndex)
                },
                show = show,
                layoutDirection = layoutDirection,
                modifier = Modifier.align(Alignment.BottomStart),
                onPagePickerVisibilityChange = onMacPagePickerVisibilityChange,
                onProgressInteractionChange = handleProgressInteraction,
            )
            if (showBadge) {
                val spread = spreads.getOrNull(spreadIndex).orEmpty().let { if(layoutDirection==Rtl)it.reversed()else it }
                ImageReaderProgressBadge(spread.map { it.pageNumber }.joinToString("-"),spreads.sumOf { it.size },badgeModifier)
            }
        }

        PANELS -> {
            check(panelsReaderState != null) { "panels reader is not initialized" }
            val readingDirection = panelsReaderState.readingDirection.collectAsState().value
            val layoutDirection = remember(readingDirection) {
                when (readingDirection) {
                    PagedReadingDirection.LEFT_TO_RIGHT -> Ltr
                    PagedReadingDirection.RIGHT_TO_LEFT -> Rtl
                }
            }
            val pages = panelsReaderState.pageMetadata.collectAsState().value
            val currentIndex = panelsReaderState.currentPageIndex.collectAsState().value
            PageSpreadProgressSlider(
                pageSpreads = pages.map { listOf(it) },
                currentSpreadIndex = currentIndex.page,
                onPageNumberChange = { targetIndex ->
                    val targetPage = pages.getOrNull(targetIndex)?.pageNumber ?: (targetIndex + 1)
                    recordJumpToPage(targetPage)
                    panelsReaderState.onPageChange(targetIndex)
                },
                show = show,
                layoutDirection = layoutDirection,
                modifier = Modifier.align(Alignment.BottomStart),
                onPagePickerVisibilityChange = onMacPagePickerVisibilityChange,
                onProgressInteractionChange = handleProgressInteraction,
            )
            if (showBadge) ImageReaderProgressBadge(pages.getOrNull(currentIndex.page)?.pageNumber?.toString(),pages.size,badgeModifier)

        }

        CONTINUOUS -> {
            val readingDirection = continuousReaderState.readingDirection.collectAsState().value
            val layoutDirection = remember(readingDirection) {
                when (readingDirection) {
                    ContinuousReadingDirection.TOP_TO_BOTTOM -> Ltr
                    ContinuousReadingDirection.LEFT_TO_RIGHT -> Ltr
                    ContinuousReadingDirection.RIGHT_TO_LEFT -> Rtl
                }
            }

            val pages = continuousReaderState.currentBookPages.collectAsState(emptyList()).value
            val pageIndex = continuousReaderState.currentBookPageIndex.collectAsState(0).value
            ProgressSlider(
                pages = pages,
                currentPageIndex = pageIndex,
                onPageNumberChange = { targetIndex ->
                    val targetPage = targetIndex + 1
                    recordJumpToPage(targetPage)
                    coroutineScope.launch { continuousReaderState.scrollToBookPage(targetPage) }
                },
                show = show,
                layoutDirection = layoutDirection,
                modifier = Modifier.align(Alignment.BottomStart),
                onPagePickerVisibilityChange = onMacPagePickerVisibilityChange,
                onProgressInteractionChange = handleProgressInteraction,
            )
            if (showBadge) ImageReaderProgressBadge(pages.getOrNull(pageIndex)?.pageNumber?.toString(),pages.size,badgeModifier)

        }
    }
}

@Composable
fun PagedReaderPagesInfo(
    pages: List<PagedReaderState.Page>,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        pages.forEach { page ->
            val pageImage = page.imageResult?.image
            val pageSize = pageImage?.originalSize?.collectAsState()?.value
            if (pageImage != null) {
                val currentSize = pageImage.currentSize.collectAsState().value
                Text(stringResource(Res.string.reader_page_number, page.metadata.pageNumber))

                if (currentSize != null) {
                    Text(
                        stringResource(Res.string.reader_page_display_size, currentSize.width, currentSize.height)
                    )
                }

                if (pageSize != null) {
                    Text(
                        stringResource(Res.string.reader_page_original_size, pageSize.width, pageSize.height)
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 5.dp))
        }
    }
}

@Composable
fun ContinuousReaderPagesInfo(
    lazyListState: LazyListState,
    waitForImage: suspend (page: PageMetadata) -> ReaderImage?,
    modifier: Modifier = Modifier,
) {
    var visiblePages by remember { mutableStateOf<List<Pair<PageMetadata, ReaderImage?>>>(emptyList()) }
    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.layoutInfo }
            .collect { layout ->
                visiblePages = layout.visibleItemsInfo
                    .mapNotNull { lazyItem ->
                        if (lazyItem.key is PageMetadata) lazyItem.key as PageMetadata
                        else null
                    }
                    .map { it to waitForImage(it) }
            }
    }

    Column(modifier) {
        for ((page, image) in visiblePages) {
            Text(
                stringResource(Res.string.reader_page_number, page.pageNumber),
                style = MaterialTheme.typography.bodyMedium
            )

            val currentSize = image?.currentSize?.collectAsState()?.value
            if (currentSize != null) {
                Text(
                    stringResource(Res.string.reader_page_display_size, currentSize.width, currentSize.height)
                )
            }

            if (page.size != null) {
                Text(
                    stringResource(Res.string.reader_page_original_size, page.size.width, page.size.height)
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 5.dp))
        }
    }
}
