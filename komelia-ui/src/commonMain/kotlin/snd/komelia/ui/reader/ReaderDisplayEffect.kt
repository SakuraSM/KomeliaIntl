package snd.komelia.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import snd.komelia.AppWindowState

@Composable
internal fun ReaderDisplayEffect(
    windowState: AppWindowState,
    keepScreenOn: Boolean,
    screenBrightness: Float?,
) {
    LaunchedEffect(windowState, keepScreenOn) {
        windowState.setKeepScreenOn(keepScreenOn)
    }
    LaunchedEffect(windowState, screenBrightness) {
        windowState.setScreenBrightness(screenBrightness)
    }
    DisposableEffect(windowState) {
        onDispose {
            windowState.setKeepScreenOn(false)
            windowState.setScreenBrightness(null)
        }
    }
}
