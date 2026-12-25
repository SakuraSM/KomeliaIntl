package snd.komelia.ui.reader.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import snd.komelia.reader.ReadingSessionTracker
import snd.komelia.reader.ReadingStatsRepository
import kotlin.time.TimeSource

private const val SESSION_TICK_INTERVAL_MS = 10_000L
private const val ACTIVITY_THROTTLE_MS = 2_000L

internal class ReaderSessionHandle(
    private val onActivity: () -> Unit,
) {
    fun reportActivity() = onActivity()
}

private class ForegroundStateHolder {
    var foreground: Boolean = true
}

private class ActivityThrottleHolder {
    var lastDispatchMonoMs: Long = Long.MIN_VALUE
}

@Composable
internal fun rememberReaderSessionEffect(
    bookId: String?,
    bookTitle: String,
    readerKind: String,
    incognito: Boolean,
    statsRepository: ReadingStatsRepository,
): ReaderSessionHandle {
    val startMark = remember(statsRepository) { TimeSource.Monotonic.markNow() }
    val tracker = remember(statsRepository) {
        ReadingSessionTracker(
            statsRepository = statsRepository,
            monotonicMs = { startMark.elapsedNow().inWholeMilliseconds },
        )
    }
    val scope = rememberCoroutineScope()
    val foregroundHolder = remember(tracker) { ForegroundStateHolder() }
    val throttleHolder = remember(tracker) { ActivityThrottleHolder() }

    ObserveAppForeground { foreground ->
        foregroundHolder.foreground = foreground
        scope.launch {
            tracker.onForegroundChanged(foreground)
        }
    }

    LaunchedEffect(tracker, bookId, bookTitle, readerKind, incognito) {
        if (!bookId.isNullOrBlank()) {
            tracker.startBook(
                bookId = bookId,
                bookTitle = bookTitle,
                readerKind = readerKind,
                incognito = incognito,
                foreground = foregroundHolder.foreground,
            )
        }
    }

    LaunchedEffect(tracker) {
        while (true) {
            delay(SESSION_TICK_INTERVAL_MS)
            tracker.onTick()
        }
    }

    DisposableEffect(tracker) {
        onDispose {
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                tracker.close()
            }
        }
    }

    return remember(tracker) {
        ReaderSessionHandle {
            val nowMono = startMark.elapsedNow().inWholeMilliseconds
            val last = throttleHolder.lastDispatchMonoMs
            if (last == Long.MIN_VALUE || nowMono - last >= ACTIVITY_THROTTLE_MS) {
                throttleHolder.lastDispatchMonoMs = nowMono
                scope.launch {
                    tracker.onUserActivity()
                }
            }
        }
    }
}
