package snd.komelia.ui.reader.session

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

private tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext?.findLifecycleOwner()
    else -> null
}

@Composable
internal actual fun ObserveAppForeground(onForegroundChanged: (Boolean) -> Unit) {
    val latestCallback by rememberUpdatedState(onForegroundChanged)
    val context = LocalView.current.context
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }

    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) {
            latestCallback(true)
            return@DisposableEffect onDispose {}
        }
        val lifecycle = lifecycleOwner.lifecycle
        latestCallback(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> latestCallback(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> latestCallback(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
        }
    }
}
