package snd.komelia.ui.reader.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny

@OptIn(ExperimentalWasmJsInterop::class)
private fun registerBrowserForegroundListeners(onForegroundChanged: (Boolean) -> Unit): JsAny = js(
    """
    (() => {
        const computeActive = () => {
            const visible = typeof document === 'undefined' || !document.hidden;
            const focused = typeof document === 'undefined' || typeof document.hasFocus !== 'function' || document.hasFocus();
            return Boolean(visible && focused);
        };
        const notify = () => onForegroundChanged(computeActive());
        notify();
        if (typeof document !== 'undefined') {
            document.addEventListener('visibilitychange', notify);
        }
        if (typeof window !== 'undefined') {
            window.addEventListener('focus', notify);
            window.addEventListener('blur', notify);
        }
        return () => {
            if (typeof document !== 'undefined') {
                document.removeEventListener('visibilitychange', notify);
            }
            if (typeof window !== 'undefined') {
                window.removeEventListener('focus', notify);
                window.removeEventListener('blur', notify);
            }
        };
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun invokeJsCleanup(cleanup: JsAny): Unit = js("cleanup()")

@OptIn(ExperimentalWasmJsInterop::class)
@Composable
internal actual fun ObserveAppForeground(onForegroundChanged: (Boolean) -> Unit) {
    val latestCallback by rememberUpdatedState(onForegroundChanged)

    DisposableEffect(Unit) {
        val cleanup = runCatching {
            registerBrowserForegroundListeners { foreground ->
                latestCallback(foreground)
            }
        }.getOrNull()
        onDispose {
            cleanup?.let { runCatching { invokeJsCleanup(it) } }
        }
    }
}
