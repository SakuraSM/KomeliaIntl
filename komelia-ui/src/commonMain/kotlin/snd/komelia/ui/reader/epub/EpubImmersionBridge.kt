package snd.komelia.ui.reader.epub

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import kotlinx.serialization.Serializable
import snd.komelia.AppWindowState
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.reader.currentReaderDeviceStatus
import snd.webview.KomeliaWebview

@Serializable
data class EpubImmersionState(
    val keepScreenOn: Boolean,
    val screenBrightness: Float?,
    val statusBarEnabled: Boolean,
    val volumeKeysNavigation: Boolean,
    val pageTurnAnimation: Boolean,
    val supportsBrightnessControl: Boolean,
    val supportsKeepScreenOn: Boolean,
    val isMobile: Boolean,
)

@Serializable
data class EpubImmersionPatch(
    val keepScreenOn: Boolean? = null,
    val screenBrightness: Float? = null,
    val clearScreenBrightness: Boolean = false,
    val statusBarEnabled: Boolean? = null,
    val volumeKeysNavigation: Boolean? = null,
    val pageTurnAnimation: Boolean? = null,
)

@Serializable
data class EpubDeviceStatusDto(
    val timeText: String,
    val batteryPercent: Int?,
    val isCharging: Boolean,
)

class EpubCommandChannel {
    private val channel = Channel<String>(Channel.BUFFERED)
    private val imeBottomChannel = Channel<Int>(Channel.CONFLATED)

    fun enqueue(command: String): Boolean {
        return channel.trySend(command).isSuccess
    }

    fun updateImeBottom(bottomDp: Int): Boolean {
        return imeBottomChannel.trySend(bottomDp.coerceAtLeast(0)).isSuccess
    }

    suspend fun awaitNext(): String? = select {
        channel.onReceiveCatching { result -> result.getOrNull() }
        imeBottomChannel.onReceiveCatching { result ->
            result.getOrNull()?.let { "ime_bottom:$it" }
        }
    }

    fun close() {
        channel.close()
        imeBottomChannel.close()
    }
}

internal fun clampBrightness(brightness: Float?): Float? {
    return brightness?.coerceIn(0.02f, 1.0f)
}

suspend fun bindEpubImmersionBridge(
    webview: KomeliaWebview,
    commandChannel: EpubCommandChannel,
    windowState: AppWindowState,
    platformType: PlatformType,
    readState: () -> EpubImmersionState,
    applyPatch: suspend (EpubImmersionPatch) -> EpubImmersionState,
    onUserActivity: () -> Unit = {},
) {
    webview.bind<Unit, String?>("waitForReaderCommand") {
        commandChannel.awaitNext()
    }
    webview.bind<Unit, EpubImmersionState>("getReaderImmersionState") {
        readState()
    }
    webview.bind<EpubImmersionPatch, EpubImmersionState>("updateReaderImmersionState") { patch ->
        applyPatch(patch)
    }
    webview.bind<Unit, EpubDeviceStatusDto>("getDeviceStatus") {
        val status = currentReaderDeviceStatus(windowState)
        EpubDeviceStatusDto(
            timeText = status.timeText,
            batteryPercent = status.batteryPercent,
            isCharging = status.isCharging,
        )
    }
    webview.bind<Unit, Unit>("reportReaderActivity") {
        onUserActivity()
    }
    // Keep parameter explicit for parity across platform callers
    @Suppress("UNUSED_EXPRESSION")
    platformType
}
