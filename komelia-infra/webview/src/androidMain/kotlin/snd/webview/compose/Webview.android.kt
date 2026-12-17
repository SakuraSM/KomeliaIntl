package snd.webview.compose

import android.graphics.Insets
import android.os.Build
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import snd.webview.KomeliaWebview

@Composable
actual fun Webview(
    onCreated: (KomeliaWebview) -> Unit,
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { WebView(it).apply {
            WebView.setWebContentsDebuggingEnabled(false)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Keep WebView bounds fixed when IME appears so overlays avoid the keyboard without triggering viewport resize.
            setOnApplyWindowInsetsListener { view, insets ->
                val withoutIme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowInsets.Builder(insets)
                        .setInsets(WindowInsets.Type.ime(), Insets.NONE)
                        .setVisible(WindowInsets.Type.ime(), false)
                        .build()
                } else {
                    @Suppress("DEPRECATION")
                    if (insets.systemWindowInsetBottom > insets.stableInsetBottom) {
                        insets.replaceSystemWindowInsets(
                            insets.systemWindowInsetLeft,
                            insets.systemWindowInsetTop,
                            insets.systemWindowInsetRight,
                            insets.stableInsetBottom,
                        )
                    } else {
                        insets
                    }
                }
                view.onApplyWindowInsets(withoutIme)
            }
        }.also { webView -> onCreated(KomeliaWebview(webView)) } },
    )
}
