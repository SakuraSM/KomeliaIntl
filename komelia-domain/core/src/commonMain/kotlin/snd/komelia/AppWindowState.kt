package snd.komelia

import kotlinx.coroutines.flow.Flow

interface AppWindowState {
    val isFullscreen: Flow<Boolean>
    val supportsBrightnessControl: Boolean get() = false
    val supportsKeepScreenOn: Boolean get() = false

    fun setFullscreen(enabled: Boolean, hideNavigationBar: Boolean = false)
    fun setStatusBarLightAppearance(isLightBackground: Boolean) {}
    fun setKeepScreenOn(enabled: Boolean) {}
    fun setScreenBrightness(brightness: Float?) {}
    fun setVolumeKeyHandler(handler: ((isVolumeUp: Boolean) -> Boolean)?) {}
    fun readBatteryStatus(): Pair<Int?, Boolean> = null to false
    fun copyTextToClipboard(text: String): Boolean = false
}
