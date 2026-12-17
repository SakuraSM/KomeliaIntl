package snd.komelia.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import snd.komelia.AppWindowState

@Serializable
data class ReaderDeviceStatus(
    val timeText: String = "",
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
)

internal expect fun currentLocalClockHhMm(): String

internal fun currentReaderDeviceStatus(windowState: AppWindowState): ReaderDeviceStatus {
    val (batteryPercent, isCharging) = windowState.readBatteryStatus()
    return ReaderDeviceStatus(
        timeText = currentLocalClockHhMm(),
        batteryPercent = batteryPercent,
        isCharging = isCharging,
    )
}

@Composable
internal fun rememberReaderDeviceStatus(
    windowState: AppWindowState,
    enabled: Boolean,
): ReaderDeviceStatus {
    var status by remember(windowState, enabled) {
        mutableStateOf(if (enabled) currentReaderDeviceStatus(windowState) else ReaderDeviceStatus())
    }
    LaunchedEffect(windowState, enabled) {
        if (!enabled) {
            status = ReaderDeviceStatus()
            return@LaunchedEffect
        }
        while (true) {
            status = currentReaderDeviceStatus(windowState)
            delay(15_000L)
        }
    }
    return status
}
