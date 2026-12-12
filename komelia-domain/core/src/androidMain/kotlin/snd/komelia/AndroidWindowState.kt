package snd.komelia

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
import androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

class AndroidWindowState(
    private val activity: StateFlow<Activity?>,
) : AppWindowState {
    override val isFullscreen = MutableStateFlow(false)
    override val supportsBrightnessControl: Boolean = true
    override val supportsKeepScreenOn: Boolean = true

    @Volatile
    private var volumeKeyHandler: ((Boolean) -> Boolean)? = null

    override fun setFullscreen(enabled: Boolean, hideNavigationBar: Boolean) {
        val activity = this.activity.value ?: return
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            val insetsController = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            if (enabled) {
                // Transient bars can consume edge Back gestures while navigation is hidden.
                insetsController.systemBarsBehavior = if (hideNavigationBar) BEHAVIOR_DEFAULT
                else BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                // Default readers retain system Back; EPUB can explicitly opt into immersion.
                if (hideNavigationBar) insetsController.hide(navigationBars())
                else insetsController.show(navigationBars())
                insetsController.hide(statusBars())
                isFullscreen.value = true
            } else {
                insetsController.show(statusBars() or navigationBars())
                insetsController.systemBarsBehavior = BEHAVIOR_DEFAULT
                isFullscreen.value = false
            }
        }
    }

    override fun setStatusBarLightAppearance(isLightBackground: Boolean) {
        val activity = this.activity.value ?: return
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            val insetsController = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            insetsController.isAppearanceLightStatusBars = isLightBackground
            insetsController.isAppearanceLightNavigationBars = isLightBackground
        }
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        val activity = this.activity.value ?: return
        activity.runOnUiThread {
            if (enabled) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    override fun setScreenBrightness(brightness: Float?) {
        val activity = this.activity.value ?: return
        val target = brightness?.coerceIn(0.02f, 1.0f)
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        activity.runOnUiThread {
            val lp = activity.window.attributes
            if (lp.screenBrightness != target) {
                lp.screenBrightness = target
                activity.window.attributes = lp
            }
        }
    }

    override fun setVolumeKeyHandler(handler: ((isVolumeUp: Boolean) -> Boolean)?) {
        volumeKeyHandler = handler
    }

    fun dispatchVolumeKey(keyCode: Int, isDown: Boolean): Boolean {
        val handler = volumeKeyHandler ?: return false
        val isVolumeUp = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> true
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return false
        }
        return if (isDown) handler(isVolumeUp) else true
    }

    override fun readBatteryStatus(): Pair<Int?, Boolean> {
        val context = activity.value ?: return null to false
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return null to false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else null
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return percent to isCharging
    }

    override fun copyTextToClipboard(text: String): Boolean {
        val context = activity.value ?: return false
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            manager.setPrimaryClip(ClipData.newPlainText("Komelia", text))
            true
        }.getOrDefault(false)
    }
}
