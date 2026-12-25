package snd.komelia.reader

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

enum class ReadingTrackerState {
    ACTIVE,
    IDLE,
    PAUSED,
    CLOSED,
}

class ReadingSessionTracker(
    private val statsRepository: ReadingStatsRepository,
    private val idleTimeoutMs: Long = 5 * 60_000L,
    private val checkpointIntervalMs: Long = 30_000L,
    private val minPersistElapsedMs: Long = 1_000L,
    private val monotonicMs: () -> Long,
    private val wallClockMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timezoneProvider: () -> Pair<String, Int> = { defaultTimezoneAndOffset(wallClockMs()) },
    private val idGenerator: () -> String = { Uuid.random().toString() },
) {
    private val mutex = Mutex()

    private val _state = MutableStateFlow(ReadingTrackerState.PAUSED)
    val state: StateFlow<ReadingTrackerState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var currentBookId: String? = null
    private var currentBookTitle: String = ""
    private var currentReaderKind: String = READER_KIND_EPUB
    private var incognito: Boolean = false
    private var isForeground: Boolean = true

    private var segmentId: String? = null
    private var segmentStartMonoMs: Long = 0L
    private var segmentStartUtcMs: Long = 0L
    private var segmentLocalDate: String = ""
    private var segmentTimezoneId: String = "UTC"
    private var segmentOffsetMinutes: Int = 0
    private var segmentCreatedAt: Long = 0L
    private var segmentPersisted: Boolean = false
    private var lastActivityMonoMs: Long = 0L
    private var lastCheckpointMonoMs: Long = 0L

    private val pendingRetries = linkedMapOf<String, ReadingSessionRecord>()

    suspend fun startBook(
        bookId: String,
        bookTitle: String,
        readerKind: String = READER_KIND_EPUB,
        incognito: Boolean = false,
        foreground: Boolean = true,
    ) = mutex.withLock {
        if (
            this.currentBookId == bookId &&
            this.currentReaderKind == readerKind &&
            this.incognito == incognito &&
            _state.value != ReadingTrackerState.CLOSED
        ) {
            if (bookTitle.isNotBlank()) {
                this.currentBookTitle = bookTitle
            }
            if (this.isForeground != foreground) {
                this.isForeground = foreground
                if (!this.incognito) {
                    if (foreground && _state.value == ReadingTrackerState.PAUSED) {
                        beginSegmentLocked(monotonicMs())
                        _state.value = ReadingTrackerState.ACTIVE
                    } else if (!foreground && _state.value == ReadingTrackerState.ACTIVE) {
                        flushCurrentSegmentLocked(END_REASON_PAUSED, monotonicMs())
                        _state.value = ReadingTrackerState.PAUSED
                    }
                }
            }
            return@withLock
        }

        if (!this.incognito) {
            flushCurrentSegmentLocked(END_REASON_BOOK_SWITCH, monotonicMs())
        } else {
            clearSegmentStateLocked()
        }
        retryPendingLocked()

        this.currentBookId = bookId
        this.currentBookTitle = bookTitle
        this.currentReaderKind = readerKind
        this.incognito = incognito
        this.isForeground = foreground

        if (incognito) {
            _state.value = ReadingTrackerState.PAUSED
            return@withLock
        }

        if (foreground) {
            beginSegmentLocked(monotonicMs())
            _state.value = ReadingTrackerState.ACTIVE
        } else {
            _state.value = ReadingTrackerState.PAUSED
        }
    }

    suspend fun onUserActivity() = mutex.withLock {
        if (_state.value == ReadingTrackerState.CLOSED || incognito || currentBookId == null) {
            return@withLock
        }
        val nowMono = monotonicMs()
        if (!isForeground) {
            return@withLock
        }
        if (nowMono - lastActivityMonoMs >= idleTimeoutMs && segmentId != null) {
            flushCurrentSegmentLocked(END_REASON_IDLE, nowMono)
            _state.value = ReadingTrackerState.IDLE
        }
        lastActivityMonoMs = nowMono
        if (_state.value == ReadingTrackerState.IDLE) {
            beginSegmentLocked(nowMono)
            _state.value = ReadingTrackerState.ACTIVE
        }
    }

    suspend fun onForegroundChanged(foreground: Boolean) = mutex.withLock {
        if (_state.value == ReadingTrackerState.CLOSED) return@withLock
        isForeground = foreground
        if (incognito || currentBookId == null) {
            _state.value = ReadingTrackerState.PAUSED
            return@withLock
        }

        val nowMono = monotonicMs()
        if (!foreground) {
            flushCurrentSegmentLocked(END_REASON_PAUSED, nowMono)
            retryPendingLocked()
            _state.value = ReadingTrackerState.PAUSED
        } else {
            retryPendingLocked()
            if (_state.value == ReadingTrackerState.PAUSED) {
                beginSegmentLocked(nowMono)
                _state.value = ReadingTrackerState.ACTIVE
            }
        }
    }

    suspend fun onTick() = mutex.withLock {
        if (_state.value == ReadingTrackerState.CLOSED) return@withLock
        if (incognito || currentBookId == null) return@withLock

        retryPendingLocked()
        if (_state.value != ReadingTrackerState.ACTIVE || !isForeground) return@withLock

        val nowMono = monotonicMs()
        val idleElapsed = nowMono - lastActivityMonoMs
        if (idleElapsed >= idleTimeoutMs) {
            flushCurrentSegmentLocked(END_REASON_IDLE, nowMono)
            retryPendingLocked()
            _state.value = ReadingTrackerState.IDLE
            return@withLock
        }

        if (nowMono - lastCheckpointMonoMs >= checkpointIntervalMs) {
            checkpointCurrentSegmentLocked(nowMono)
        }
    }

    suspend fun recordExplicitCompletion(
        bookId: String,
        bookTitle: String,
        source: String = "reader",
    ) = mutex.withLock {
        if (incognito) return@withLock
        val nowWall = wallClockMs()
        val (tzId, offsetMin) = timezoneProvider()
        val localDate = localDateForUtc(nowWall, offsetMin)
        val record = ReadingCompletionRecord(
            id = "completion:$bookId:$source",
            bookId = bookId,
            bookTitle = bookTitle,
            completedAt = nowWall,
            localDate = localDate,
            source = source,
            updatedAt = nowWall,
            deletedAt = null,
            syncVersion = 1L,
        )
        try {
            statsRepository.upsertCompletion(record)
            _lastError.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _lastError.value = e.message ?: "Failed to record completion"
        }
    }

    suspend fun close() = mutex.withLock {
        if (_state.value == ReadingTrackerState.CLOSED) return@withLock
        if (!incognito) {
            flushCurrentSegmentLocked(END_REASON_CLOSED, monotonicMs())
            retryPendingLocked()
        } else {
            clearSegmentStateLocked()
        }
        _state.value = ReadingTrackerState.CLOSED
    }

    fun pendingRetryCount(): Int = pendingRetries.size

    private fun beginSegmentLocked(nowMono: Long) {
        val nowWall = wallClockMs()
        val (tzId, offsetMin) = timezoneProvider()
        segmentId = idGenerator()
        segmentStartMonoMs = nowMono
        segmentStartUtcMs = nowWall
        segmentTimezoneId = tzId
        segmentOffsetMinutes = offsetMin
        segmentLocalDate = localDateForUtc(nowWall, offsetMin)
        segmentCreatedAt = nowWall
        segmentPersisted = false
        lastActivityMonoMs = nowMono
        lastCheckpointMonoMs = nowMono
    }

    private suspend fun checkpointCurrentSegmentLocked(nowMono: Long) {
        val id = segmentId ?: return
        val bookId = currentBookId ?: return
        val elapsedMs = (nowMono - segmentStartMonoMs).coerceAtLeast(0L)
        if (!segmentPersisted && elapsedMs < minPersistElapsedMs) return

        val nowWall = wallClockMs()
        val record = ReadingSessionRecord(
            id = id,
            bookId = bookId,
            bookTitle = currentBookTitle,
            readerKind = currentReaderKind,
            startUtcMs = segmentStartUtcMs,
            endUtcMs = segmentStartUtcMs + elapsedMs,
            elapsedMs = elapsedMs,
            localDate = segmentLocalDate,
            timezoneId = segmentTimezoneId,
            offsetMinutes = segmentOffsetMinutes,
            endReason = END_REASON_ACTIVE_CHECKPOINT,
            createdAt = segmentCreatedAt,
            updatedAt = nowWall,
            deletedAt = null,
            syncVersion = 1L,
        )
        lastCheckpointMonoMs = nowMono
        if (persistSessionLocked(record)) {
            segmentPersisted = true
        }
    }

    private suspend fun flushCurrentSegmentLocked(endReason: String, endMono: Long) {
        val id = segmentId
        val bookId = currentBookId
        if (id == null || bookId == null) {
            clearSegmentStateLocked()
            return
        }

        // Lifecycle callbacks may arrive before a delayed timer tick.
        val idle = endMono - lastActivityMonoMs >= idleTimeoutMs
        val effectiveEnd = if (idle) lastActivityMonoMs + idleTimeoutMs else endMono
        val elapsedMs = (effectiveEnd - segmentStartMonoMs).coerceAtLeast(0L)
        if (elapsedMs >= minPersistElapsedMs || segmentPersisted) {
            val nowWall = wallClockMs()
            val record = ReadingSessionRecord(
                id = id,
                bookId = bookId,
                bookTitle = currentBookTitle,
                readerKind = currentReaderKind,
                startUtcMs = segmentStartUtcMs,
                endUtcMs = segmentStartUtcMs + elapsedMs,
                elapsedMs = elapsedMs,
                localDate = segmentLocalDate,
                timezoneId = segmentTimezoneId,
                offsetMinutes = segmentOffsetMinutes,
                endReason = if (idle) END_REASON_IDLE else endReason,
                createdAt = segmentCreatedAt,
                updatedAt = nowWall,
                deletedAt = null,
                syncVersion = 1L,
            )
            persistSessionLocked(record)
        }
        clearSegmentStateLocked()
    }

    private suspend fun persistSessionLocked(record: ReadingSessionRecord): Boolean {
        return try {
            statsRepository.upsertSession(record)
            pendingRetries.remove(record.id)
            if (pendingRetries.isEmpty()) _lastError.value = null
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            pendingRetries[record.id] = record
            _lastError.value = e.message ?: "Failed to save reading session"
            false
        }
    }

    private suspend fun retryPendingLocked() {
        if (pendingRetries.isEmpty()) return
        val copy = pendingRetries.values.toList()
        for (pending in copy) {
            try {
                statsRepository.upsertSession(pending)
                pendingRetries.remove(pending.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _lastError.value = e.message ?: "Failed to retry saving reading session"
            }
        }
        if (pendingRetries.isEmpty()) {
            _lastError.value = null
        }
    }

    private fun clearSegmentStateLocked() {
        segmentId = null
        segmentPersisted = false
    }
}

fun defaultTimezoneAndOffset(utcMs: Long): Pair<String, Int> {
    val tz = TimeZone.currentSystemDefault()
    val offset = tz.offsetAt(Instant.fromEpochMilliseconds(utcMs))
    return tz.id to (offset.totalSeconds / 60)
}

internal fun localDateForUtc(utcMs: Long, offsetMinutes: Int): String {
    val clamped = offsetMinutes.coerceIn(-18 * 60, 18 * 60)
    val tz = kotlinx.datetime.FixedOffsetTimeZone(kotlinx.datetime.UtcOffset(minutes = clamped))
    return Instant.fromEpochMilliseconds(utcMs).toLocalDateTime(tz).date.toString()
}
