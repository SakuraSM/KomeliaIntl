package snd.komelia.ui.reader.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.beans.PropertyChangeListener

@Composable
internal actual fun ObserveAppForeground(onForegroundChanged: (Boolean) -> Unit) {
    val latestCallback by rememberUpdatedState(onForegroundChanged)

    DisposableEffect(Unit) {
        if (runCatching { GraphicsEnvironment.isHeadless() }.getOrDefault(true)) {
            latestCallback(true)
            return@DisposableEffect onDispose {}
        }
        val focusManager = runCatching { KeyboardFocusManager.getCurrentKeyboardFocusManager() }.getOrNull()
        if (focusManager == null) {
            latestCallback(true)
            return@DisposableEffect onDispose {}
        }
        latestCallback(runCatching { focusManager.activeWindow != null }.getOrDefault(true))
        val listener = PropertyChangeListener { event ->
            if (event.propertyName == "activeWindow") {
                latestCallback(event.newValue != null)
            }
        }
        focusManager.addPropertyChangeListener("activeWindow", listener)
        onDispose {
            focusManager.removePropertyChangeListener("activeWindow", listener)
        }
    }
}
