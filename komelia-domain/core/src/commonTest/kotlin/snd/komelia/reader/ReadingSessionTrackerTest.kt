package snd.komelia.reader

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingSessionTrackerTest {
    @Test
    fun delayedTickCannotCountSuspendedTime() = runTest {
        val repo = InMemoryReadingStatsRepository()
        var mono = 0L
        val tracker = ReadingSessionTracker(statsRepository = repo, monotonicMs = { mono })
        tracker.startBook("a", "A")
        mono = 900_000L
        tracker.onUserActivity()
        mono += 20_000L
        tracker.onForegroundChanged(false)
        tracker.onForegroundChanged(true)
        mono += 900_000L
        tracker.close()
        assertEquals(listOf(20_000L, 300_000L, 300_000L), repo.getAllSessions().map { it.elapsedMs }.sorted())
    }

    @Test
    fun startBookWithUpdatedTitleUpdatesSameSegmentWithoutSplitting() = runTest {
        val repo = InMemoryReadingStatsRepository()
        var mono = 0L
        val tracker = ReadingSessionTracker(
            statsRepository = repo,
            monotonicMs = { mono },
        )
        tracker.startBook(bookId = "b1", bookTitle = "")
        mono = 15_000L
        tracker.startBook(bookId = "b1", bookTitle = "三体")
        mono = 30_000L
        tracker.close()

        val sessions = repo.getAllSessions()
        assertEquals(1, sessions.size)
        assertEquals("三体", sessions.single().bookTitle)
        assertEquals(30_000L, sessions.single().elapsedMs)
    }


    @Test
    fun checkpointReusesSegmentIdIdleCapsAtFiveMinutesAndSwitchFlushes() = runTest {
        val repo = InMemoryReadingStatsRepository()
        var mono = 1_000L
        var wall = 1_700_000_000_000L
        var seq = 0
        val tracker = ReadingSessionTracker(
            statsRepository = repo,
            idleTimeoutMs = 300_000L,
            checkpointIntervalMs = 30_000L,
            minPersistElapsedMs = 1_000L,
            monotonicMs = { mono },
            wallClockMs = { wall },
            timezoneProvider = { "Asia/Shanghai" to 480 },
            idGenerator = { "seg-${++seq}" },
        )

        tracker.startBook(bookId = "book-1", bookTitle = "Book 1", readerKind = READER_KIND_EPUB, incognito = false)
        assertEquals(ReadingTrackerState.ACTIVE, tracker.state.value)

        // Advance 35s with activity at 20s -> checkpoint fires and reuses seg-1
        mono += 20_000L
        wall += 20_000L
        tracker.onUserActivity()
        mono += 15_000L
        wall += 15_000L
        tracker.onTick()

        val afterFirstCheckpoint = repo.getAllSessions()
        assertEquals(1, afterFirstCheckpoint.size)
        assertEquals("seg-1", afterFirstCheckpoint.single().id)
        assertEquals(35_000L, afterFirstCheckpoint.single().elapsedMs)
        assertEquals(END_REASON_ACTIVE_CHECKPOINT, afterFirstCheckpoint.single().endReason)

        // No further activity; advance 6 minutes past last activity (last activity was at 21_000)
        mono = 21_000L + 360_000L
        wall += 346_000L
        tracker.onTick()
        assertEquals(ReadingTrackerState.IDLE, tracker.state.value)
        val afterIdle = repo.getAllSessions()
        assertEquals(1, afterIdle.size)
        assertEquals("seg-1", afterIdle.single().id)
        // Capped at lastActivity (21_000) + idleTimeout (300_000) - start (1_000) = 320_000ms
        assertEquals(320_000L, afterIdle.single().elapsedMs)
        assertEquals(END_REASON_IDLE, afterIdle.single().endReason)

        // User wakes up from idle -> starts new segment seg-2, then switches book -> flushes seg-2
        mono += 5_000L
        wall += 5_000L
        tracker.onUserActivity()
        assertEquals(ReadingTrackerState.ACTIVE, tracker.state.value)
        mono += 45_000L
        wall += 45_000L
        tracker.startBook(bookId = "book-2", bookTitle = "Book 2", readerKind = READER_KIND_IMAGE, incognito = false)

        val afterSwitch = repo.getAllSessions()
        assertEquals(2, afterSwitch.size)
        val seg2 = afterSwitch.first { it.id == "seg-2" }
        assertEquals("book-1", seg2.bookId)
        assertEquals(45_000L, seg2.elapsedMs)
        assertEquals(END_REASON_BOOK_SWITCH, seg2.endReason)

        // Pause -> foreground -> close seg-3
        mono += 12_000L
        wall += 12_000L
        tracker.onForegroundChanged(false)
        assertEquals(ReadingTrackerState.PAUSED, tracker.state.value)
        val seg3 = repo.getAllSessions().first { it.id == "seg-3" }
        assertEquals(READER_KIND_IMAGE, seg3.readerKind)
        assertEquals(12_000L, seg3.elapsedMs)
        assertEquals(END_REASON_PAUSED, seg3.endReason)

        tracker.close()
        assertEquals(ReadingTrackerState.CLOSED, tracker.state.value)
    }

    @Test
    fun incognitoWritesZeroSessionsAndCompletions() = runTest {
        val repo = InMemoryReadingStatsRepository()
        var mono = 10_000L
        var wall = 1_700_000_000_000L
        val tracker = ReadingSessionTracker(
            statsRepository = repo,
            monotonicMs = { mono },
            wallClockMs = { wall },
            timezoneProvider = { "UTC" to 0 },
        )

        tracker.startBook(bookId = "secret-book", bookTitle = "Secret", incognito = true)
        mono += 40_000L
        wall += 40_000L
        tracker.onUserActivity()
        tracker.onTick()
        tracker.onForegroundChanged(false)
        tracker.onForegroundChanged(true)
        tracker.recordExplicitCompletion(bookId = "secret-book", bookTitle = "Secret")
        tracker.close()

        assertTrue(repo.getAllSessionsIncludingDeleted().isEmpty())
        assertTrue(repo.getAllCompletionsIncludingDeleted().isEmpty())
    }

    @Test
    fun failedPersistenceRetainsSegmentForRetryAndSucceedsOnNextFlush() = runTest {
        val delegate = InMemoryReadingStatsRepository()
        var failWrites = true
        val flakyRepo = object : ReadingStatsRepository by delegate {
            override suspend fun upsertSession(session: ReadingSessionRecord) {
                if (failWrites) throw IllegalStateException("disk busy")
                delegate.upsertSession(session)
            }
        }

        var mono = 0L
        var wall = 1_700_000_000_000L
        var seq = 0
        val tracker = ReadingSessionTracker(
            statsRepository = flakyRepo,
            monotonicMs = { mono },
            wallClockMs = { wall },
            timezoneProvider = { "UTC" to 0 },
            idGenerator = { "seg-${++seq}" },
        )

        tracker.startBook("book-1", "Book 1")
        mono += 35_000L
        wall += 35_000L
        tracker.onTick()
        assertEquals(1, tracker.pendingRetryCount())
        assertEquals("disk busy", tracker.lastError.value)
        assertTrue(delegate.getAllSessions().isEmpty())

        // Recover DB and close -> pending retry flushes cleanly without losing data
        failWrites = false
        mono += 10_000L
        wall += 10_000L
        tracker.close()

        assertEquals(0, tracker.pendingRetryCount())
        assertNull(tracker.lastError.value)
        val saved = delegate.getAllSessions().single()
        assertEquals("seg-1", saved.id)
        assertEquals(45_000L, saved.elapsedMs)
        assertEquals(END_REASON_CLOSED, saved.endReason)
    }
}
