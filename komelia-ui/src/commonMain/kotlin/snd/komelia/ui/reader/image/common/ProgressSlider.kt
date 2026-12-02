package snd.komelia.ui.reader.image.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.LayoutDirection.Ltr
import androidx.compose.ui.unit.LayoutDirection.Rtl
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.crossfade
import coil3.size.Precision
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_next_page
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_previous_page
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import snd.komelia.image.coil.BookPageThumbnailRequest
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.common.components.AppSliderDefaults
import snd.komelia.ui.common.components.KomeliaChromeSurface
import snd.komelia.ui.common.components.KomeliaDropdownMenu
import snd.komelia.ui.reader.image.PageMetadata

@Composable
fun ProgressSlider(
    pages: List<PageMetadata>,
    currentPageIndex: Int,
    onPageNumberChange: (Int) -> Unit,
    show: Boolean,
    layoutDirection: LayoutDirection,
    modifier: Modifier = Modifier,
    onPagePickerVisibilityChange: (Boolean) -> Unit = {},
    onProgressInteractionChange: (Boolean) -> Unit = {},

) {
    PageSpreadProgressSlider(
        pageSpreads = pages.map { listOf(it) },
        currentSpreadIndex = currentPageIndex,
        onPageNumberChange = onPageNumberChange,
        show = show,
        layoutDirection = layoutDirection,
        modifier = modifier,
        onPagePickerVisibilityChange = onPagePickerVisibilityChange,
        onProgressInteractionChange = onProgressInteractionChange,
    )
}

@Composable
fun PageSpreadProgressSlider(
    pageSpreads: List<List<PageMetadata>>,
    currentSpreadIndex: Int,
    onPageNumberChange: (Int) -> Unit,
    show: Boolean,
    layoutDirection: LayoutDirection,
    modifier: Modifier = Modifier,
    onPagePickerVisibilityChange: (Boolean) -> Unit = {},
    onProgressInteractionChange: (Boolean) -> Unit = {},

) {
    if (pageSpreads.isEmpty()) return

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered = interactionSource.collectIsHoveredAsState()
    if (LocalMacOS.current) {
        MacPageSpreadControls(pageSpreads, currentSpreadIndex, onPageNumberChange, show || isHovered.value,
            layoutDirection, modifier.hoverable(interactionSource), onPagePickerVisibilityChange)
        return
    }

    Box(
        modifier = modifier.then(
            Modifier
                .fillMaxWidth()
                .hoverable(interactionSource)
        )
    ) {
        if (show || isHovered.value) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Slider(
                        pageSpreads = pageSpreads,
                        currentSpreadIndex = currentSpreadIndex,
                        onPageNumberChange = onPageNumberChange,
                        layoutDirection = layoutDirection,
                        onProgressInteractionChange = onProgressInteractionChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun MacPageSpreadControls(
    pageSpreads: List<List<PageMetadata>>,
    currentSpreadIndex: Int,
    onPageNumberChange: (Int) -> Unit,
    show: Boolean,
    layoutDirection: LayoutDirection,
    modifier: Modifier,
    onPagePickerVisibilityChange: (Boolean) -> Unit,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val currentIndex = currentSpreadIndex.coerceIn(0, pageSpreads.lastIndex)
    val spread = pageSpreads[currentIndex].let { if (layoutDirection == Rtl) it.reversed() else it }
    val label = spread.joinToString("-") { it.pageNumber.toString() }
    DisposableEffect(Unit) { onDispose { onPagePickerVisibilityChange(false) } }
    Box(modifier.fillMaxWidth()) {
        if (show || pickerOpen) CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Surface(modifier = Modifier.align(Alignment.Center).padding(vertical = 10.dp).testTag("mac-reader-page-controls"),
                color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 4.dp) {
                Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    OutlinedIconButton(onClick = { onPageNumberChange(currentIndex - 1) },
                        enabled = currentIndex > 0, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, stringResource(Res.string.reader_previous_page))
                    }
                    Box {
                        TextButton(onClick = { pickerOpen = true; onPagePickerVisibilityChange(true) }) {
                            Text("$label / ${pageSpreads.sumOf { it.size }}", style = MaterialTheme.typography.labelLarge)
                        }
                        KomeliaDropdownMenu(pickerOpen, onDismissRequest = {
                            pickerOpen = false
                            onPagePickerVisibilityChange(false)
                        }) {
                            Box(Modifier.width(360.dp)) {
                                Slider(pageSpreads, currentIndex, onPageNumberChange, layoutDirection)
                            }
                        }
                    }
                    OutlinedIconButton(onClick = { onPageNumberChange(currentIndex + 1) },
                        enabled = currentIndex < pageSpreads.lastIndex, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ChevronRight, stringResource(Res.string.reader_next_page))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Slider(
    pageSpreads: List<List<PageMetadata>>,
    currentSpreadIndex: Int,
    onPageNumberChange: (Int) -> Unit,
    layoutDirection: LayoutDirection,
    onProgressInteractionChange: (Boolean) -> Unit = {},
) {
    var currentPos by remember { mutableStateOf(currentSpreadIndex) }
    val currentSpread = remember(pageSpreads, currentPos) { pageSpreads.getOrElse(currentPos) { pageSpreads.last() } }
    val label = remember(currentSpread, pageSpreads, currentPos) {
        val spread = when (layoutDirection) {
            Ltr -> currentSpread
            Rtl -> currentSpread.reversed()
        }
        spread.map { it.pageNumber }.joinToString("-")

    }

    val sliderFocus = remember { FocusRequester() }
    val commitPage by rememberUpdatedState(onPageNumberChange)
    val readingIndex by rememberUpdatedState(currentSpreadIndex)
    val handleInteraction by rememberUpdatedState(onProgressInteractionChange)
    var pointerActive by remember { mutableStateOf(false) }
    LaunchedEffect(currentSpreadIndex) {
        if (!pointerActive) currentPos = currentSpreadIndex
    }
    val sliderValue by derivedStateOf { currentPos.toFloat() }

    val sliderState = rememberSliderState(
        value = sliderValue,
        onValueChange = {
            currentPos = it.roundToInt()
        },
        onValueChangeFinished = {
            onPageNumberChange(currentPos)
        },
        steps = remember(pageSpreads.size) { (pageSpreads.size - 2).coerceAtLeast(0) },
        valueRange = remember(pageSpreads.size) { 0f..(pageSpreads.size - 1).toFloat() },
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (pointerActive) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(16.dp))
                    .padding(6.dp)
            ) {
                for (pageMetadata in currentSpread) {
                    BookPageThumbnail(
                        page = pageMetadata,
                        modifier = Modifier.height(300.dp).widthIn(min = 210.dp)
                    )
                }
            }
        }

        KomeliaChromeSurface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(32.dp),
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = currentPos > 0,
                    onClick = {
                        currentPos = (currentPos - 1).coerceAtLeast(0)
                        onPageNumberChange(currentPos)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(Res.string.reader_previous_page),
                    )
                }

                Text(
                    text = label,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.defaultMinSize(minWidth = 28.dp),
                )

                Box(Modifier.weight(1f)) {
                    // The native slider retains keyboard and accessibility actions. The touch
                    // surface distinguishes a released preview from a cancelled Android gesture.
                    Slider(
                        state = sliderState,
                        modifier = Modifier.fillMaxWidth().focusRequester(sliderFocus),
                        colors = AppSliderDefaults.colors(),
                        thumb = { AppSliderDefaults.Thumb() },
                        track = { AppSliderDefaults.Track(it) },
                    )
                    Box(Modifier.matchParentSize().pointerInput(pageSpreads.size, layoutDirection) {
                        val lastIndex = pageSpreads.lastIndex
                        fun pageAt(x: Float): Int {
                            val width = size.width.toFloat()
                            val inset = (AppSliderDefaults.thumbSize.toPx() / 2).coerceAtMost(width / 2f)
                            val trackWidth = (width - 2 * inset).coerceAtLeast(1f)
                            val fraction = ((x - inset) / trackWidth).coerceIn(0f, 1f)
                            return ((if (layoutDirection == Rtl) 1f - fraction else fraction) * lastIndex).roundToInt()
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            sliderFocus.requestFocus()
                            pointerActive = true
                            handleInteraction(true)
                            currentPos = pageAt(down.position.x)
                            var released = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (pointer.isConsumed) break
                                    currentPos = pageAt(pointer.position.x)
                                    released = pointer.changedToUp()
                                    pointer.consume()
                                    if (!pointer.pressed) break
                                }
                                if (released) commitPage(currentPos)
                            } finally {
                                if (!released) currentPos = readingIndex
                                pointerActive = false
                                handleInteraction(false)
                            }
                        }
                    })
                }

                Text(
                    text = pageSpreads.sumOf { it.size }.toString(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.defaultMinSize(minWidth = 28.dp),
                )

                IconButton(
                    enabled = currentPos < pageSpreads.lastIndex,
                    onClick = {
                        currentPos = (currentPos + 1).coerceAtMost(pageSpreads.lastIndex)
                        onPageNumberChange(currentPos)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(Res.string.reader_next_page),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookPageThumbnail(
    page: PageMetadata,
//    image: ImageResult?,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .border(BorderStroke(2.dp, MaterialTheme.colorScheme.surface), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val context = LocalPlatformContext.current
        val request = remember(page) {
            val pageId = page.toPageId()
            ImageRequest.Builder(context)
                .data(BookPageThumbnailRequest(page.bookId, page.pageNumber))
                .memoryCacheKey(pageId.toString())
                .diskCacheKey(pageId.toString())
                .precision(Precision.INEXACT)
                .crossfade(true)
                .build()
        }

//        val painter = remember(image) { image?.image?.asPainter(context) }
//        if (painter != null) {
//            Image(
//                painter = painter,
//                contentDescription = null,
//                contentScale = ContentScale.Fit,
//                modifier = modifier
//            )
//        }
        AsyncImage(request, null)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun rememberSliderState(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    steps: Int = 0,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
): SliderState {

    val state = remember(steps, valueRange) {
        SliderState(value, steps, onValueChangeFinished, valueRange)
    }

    state.onValueChangeFinished = onValueChangeFinished
    state.onValueChange = onValueChange
    state.value = value
    return state
}
