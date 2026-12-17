package snd.komelia.ui.reader

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import snd.komelia.AppWindowState
import kotlin.test.assertEquals

class ReaderDisplayEffectTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun appliesBrightnessAndKeepScreenOnAndRestoresOnDispose() {
        val window = RecordingDisplayWindowState()
        val active = mutableStateOf(true)
        val keepScreenOn = mutableStateOf(true)
        val brightness = mutableStateOf<Float?>(0.42f)

        compose.setContent {
            if (active.value) {
                ReaderDisplayEffect(window, keepScreenOn.value, brightness.value)
            }
        }
        compose.runOnIdle {
            assertEquals(true, window.keepScreenOnHistory.last())
            assertEquals(0.42f, window.brightnessHistory.last())
            brightness.value = null
            keepScreenOn.value = false
        }
        compose.runOnIdle {
            assertEquals(false, window.keepScreenOnHistory.last())
            assertEquals(null, window.brightnessHistory.last())
            keepScreenOn.value = true
            brightness.value = 0.85f
        }
        compose.runOnIdle {
            assertEquals(true, window.keepScreenOnHistory.last())
            assertEquals(0.85f, window.brightnessHistory.last())
            active.value = false
        }
        compose.runOnIdle {
            assertEquals(false, window.keepScreenOnHistory.last())
            assertEquals(null, window.brightnessHistory.last())
        }
    }

    private class RecordingDisplayWindowState : AppWindowState {
        override val isFullscreen = MutableStateFlow(false)
        val keepScreenOnHistory = mutableListOf<Boolean>()
        val brightnessHistory = mutableListOf<Float?>()

        override fun setFullscreen(enabled: Boolean, hideNavigationBar: Boolean) {
            isFullscreen.value = enabled
        }

        override fun setKeepScreenOn(enabled: Boolean) {
            keepScreenOnHistory += enabled
        }

        override fun setScreenBrightness(brightness: Float?) {
            brightnessHistory += brightness
        }
    }
}
