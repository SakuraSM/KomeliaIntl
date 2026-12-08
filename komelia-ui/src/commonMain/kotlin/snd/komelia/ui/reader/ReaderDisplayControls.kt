package snd.komelia.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_brightness
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_brightness_follow_system
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_brightness_percent
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_immersion_section
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_jump_dismiss
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_jump_return_page
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_keep_screen_on
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_status_bar
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_status_bar_desc
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import snd.komelia.AppWindowState
import snd.komelia.ui.common.components.AppSliderDefaults
import snd.komelia.ui.common.components.SwitchWithLabel
import snd.komelia.ui.platform.cursorForHand

internal fun formatReaderMicroProgress(currentPage: Int, totalPages: Int): String {
    if (totalPages <= 0) return ""
    val clampedPage = currentPage.coerceIn(1, totalPages)
    val percent = ((clampedPage.toFloat() / totalPages.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    return "$clampedPage / $totalPages · $percent%"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderImmersionControls(
    windowState: AppWindowState,
    keepScreenOn: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    screenBrightness: Float?,
    onScreenBrightnessChange: (Float?) -> Unit,
    statusBarEnabled: Boolean,
    onStatusBarEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showSectionTitle: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showSectionTitle) {
            Text(
                text = stringResource(Res.string.reader_immersion_section),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (windowState.supportsBrightnessControl) {
            val followSystem = screenBrightness == null
            val sliderValue = (screenBrightness ?: 0.55f).coerceIn(0.05f, 1.0f)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessMedium,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(Res.string.reader_brightness),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (!followSystem) {
                        Text(
                            text = stringResource(Res.string.reader_brightness_percent, (sliderValue * 100f).roundToInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilterChip(
                        selected = followSystem,
                        onClick = {
                            if (followSystem) onScreenBrightnessChange(sliderValue)
                            else onScreenBrightnessChange(null)
                        },
                        label = {
                            Text(
                                text = stringResource(Res.string.reader_brightness_follow_system),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                    )
                }
                Slider(
                    value = sliderValue,
                    onValueChange = { onScreenBrightnessChange(it.coerceIn(0.05f, 1.0f)) },
                    valueRange = 0.05f..1.0f,
                    thumb = { AppSliderDefaults.Thumb() },
                    track = { AppSliderDefaults.Track(it) },
                )
            }
        }

        if (windowState.supportsKeepScreenOn) {
            SwitchWithLabel(
                checked = keepScreenOn,
                onCheckedChange = onKeepScreenOnChange,
                label = { Text(stringResource(Res.string.reader_keep_screen_on)) },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        SwitchWithLabel(
            checked = statusBarEnabled,
            onCheckedChange = onStatusBarEnabledChange,
            label = { Text(stringResource(Res.string.reader_status_bar)) },
            supportingText = { Text(stringResource(Res.string.reader_status_bar_desc)) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun ReaderMicroStatusBar(
    enabled: Boolean,
    controlsVisible: Boolean,
    bookTitle: String?,
    currentPage: Int,
    totalPages: Int,
    deviceStatus: ReaderDeviceStatus,
    modifier: Modifier = Modifier,
) {
    if (!enabled || controlsVisible || totalPages <= 0) return

    val progressText = formatReaderMicroProgress(currentPage, totalPages)
    val batteryText = deviceStatus.batteryPercent?.let { pct ->
        if (deviceStatus.isCharging) "⚡$pct%" else "$pct%"
    }
    val rightMeta = listOfNotNull(deviceStatus.timeText.takeIf { it.isNotEmpty() }, batteryText)
        .joinToString(" · ")

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        if (!bookTitle.isNullOrBlank()) {
            MicroStatusPill(
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Text(
                    text = bookTitle,
                    style = microStatusTextStyle(),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (progressText.isNotEmpty()) {
                MicroStatusPill {
                    Text(
                        text = progressText,
                        style = microStatusTextStyle(),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                        maxLines = 1,
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (rightMeta.isNotEmpty()) {
                MicroStatusPill {
                    Text(
                        text = rightMeta,
                        style = microStatusTextStyle(),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MicroStatusPill(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
    ) {
        Box(modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)) {
            content()
        }
    }
}

private fun microStatusTextStyle(): TextStyle = TextStyle(
    fontSize = 11.sp,
    lineHeight = 14.sp,
    fontFeatureSettings = "tnum",
)

@Composable
fun BoxScope.ReaderJumpUndoPill(
    returnPage: Int?,
    onReturn: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = returnPage != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        val page = returnPage ?: return@AnimatedVisibility
        val pillShape = RoundedCornerShape(999.dp)
        Surface(
            shape = pillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = 6.dp,
            modifier = Modifier.clip(pillShape),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clickable { onReturn(page) }
                        .cursorForHand()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(Res.string.reader_jump_return_page, page),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.reader_jump_dismiss),
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
