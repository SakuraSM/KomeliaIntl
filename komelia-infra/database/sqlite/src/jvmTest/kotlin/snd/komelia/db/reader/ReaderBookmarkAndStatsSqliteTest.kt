package snd.komelia.db.reader

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import snd.komelia.db.KomeliaDatabase
import snd.komelia.reader.END_REASON_ACTIVE_CHECKPOINT
import snd.komelia.reader.END_REASON_CLOSED
import snd.komelia.reader.END_REASON_INTERRUPTED
import snd.komelia.reader.READER_KIND_EPUB
import snd.komelia.reader.READER_KIND_IMAGE
import snd.komelia.reader.ReaderBookmark
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.ReadingSessionRecord
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderBookmarkAndStatsSqliteTest {
    @Test
    fun importRollbackIncludesRepositoryWrites() = runBlocking {
        val database = KomeliaDatabase(createTempDirectory("reader-rollback").toString()).app
        val bookmarks = ExposedReaderBookmarkRepository(database)
        val failure = runCatching {
            snd.komelia.db.ExposedTransactionTemplate(database).execute {
                bookmarks.upsertRaw(ReaderBookmark("id", "book", chapterHref = "a", createdAt = 1, updatedAt = 1))
                check(bookmarks.getAll().size == 1)
                error("interrupted")
            }
        }.exceptionOrNull()
        assertEquals("interrupted", failure?.message)
        assertTrue(bookmarks.getAll().isEmpty())
    }


    @Test
    fun bookmarksPersistSoftDeleteAndSurviveDatabaseReopen() = runBlocking {
        val directory = createTempDirectory("komelia-bookmarks-sqlite").toString()
        val repo1 = ExposedReaderBookmarkRepository(KomeliaDatabase(directory).app)

        val bm1 = ReaderBookmark(
            id = "bm-1",
            bookId = "book-1",
            bookTitle = "三体",
            chapterHref = "/api/v1/books/book-1/resource/OEBPS/ch1.xhtml#top",
            chapterTitle = "第一章",
            label = "科学边界",
            excerpt = "整个人类历史也是偶然",
            progression = 0.25,
            characterOffset = 120L,
            locatorJson = """{"href":"OEBPS/ch1.xhtml","locations":{"progression":0.25}}""",
            engine = "komga",
            createdAt = 1000L,
            updatedAt = 1000L,
        )
        val bm2 = ReaderBookmark(
            id = "bm-2",
            bookId = "book-2",
            bookTitle = "沙丘",
            chapterHref = "OEBPS/ch3.xhtml",
            label = "厄拉科斯",
            progression = 0.75,
            engine = "ttu",
            createdAt = 2000L,
            updatedAt = 2000L,
        )

        repo1.upsert(bm1)
        repo1.upsert(bm2)

        assertEquals(listOf("bm-1"), repo1.observeByBook("book-1").first().map { it.id })
        assertEquals("OEBPS/ch1.xhtml", repo1.getByBook("book-1").single().chapterHref)
        assertEquals(listOf("bm-2", "bm-1"), repo1.observeAll().first().map { it.id })

        repo1.delete("book-1", "bm-1")

        val repo2 = ExposedReaderBookmarkRepository(KomeliaDatabase(directory).app)
        assertTrue(repo2.getByBook("book-1").isEmpty())
        assertEquals(listOf("bm-2"), repo2.getAll().map { it.id })
        val allWithDeleted = repo2.getAllIncludingDeleted()
        assertEquals(2, allWithDeleted.size)
        val deletedBm1 = allWithDeleted.first { it.id == "bm-1" }
        assertNotNull(deletedBm1.deletedAt)
        assertEquals(2L, deletedBm1.syncVersion)
    }

    @Test
    fun readingSessionsCheckpointsInterruptRecoveryCompletionsAndGoalsPersist() = runBlocking {
        val directory = createTempDirectory("komelia-stats-sqlite").toString()
        val repo1 = ExposedReadingStatsRepository(KomeliaDatabase(directory).app)

        val openCheckpoint = ReadingSessionRecord(
            id = "sess-open",
            bookId = "book-1",
            bookTitle = "三体",
            readerKind = READER_KIND_EPUB,
            startUtcMs = 10_000L,
            endUtcMs = 40_000L,
            elapsedMs = 30_000L,
            localDate = "2026-12-18",
            timezoneId = "Asia/Shanghai",
            offsetMinutes = 480,
            endReason = END_REASON_ACTIVE_CHECKPOINT,
            createdAt = 10_000L,
            updatedAt = 40_000L,
        )
        val closedSession = ReadingSessionRecord(
            id = "sess-closed",
            bookId = "book-2",
            bookTitle = "棋魂",
            readerKind = READER_KIND_IMAGE,
            startUtcMs = 50_000L,
            endUtcMs = 110_000L,
            elapsedMs = 60_000L,
            localDate = "2026-12-18",
            timezoneId = "Asia/Shanghai",
            offsetMinutes = 480,
            endReason = END_REASON_CLOSED,
            createdAt = 50_000L,
            updatedAt = 110_000L,
        )

        repo1.upsertSession(openCheckpoint)
        repo1.upsertSession(openCheckpoint.copy(endUtcMs = 70_000L, elapsedMs = 60_000L, updatedAt = 70_000L))
        repo1.upsertSession(closedSession)
        repo1.upsertCompletion(
            ReadingCompletionRecord(
                id = "completion:book-2:reader",
                bookId = "book-2",
                bookTitle = "棋魂",
                completedAt = 110_000L,
                localDate = "2026-12-18",
                source = "reader",
                updatedAt = 110_000L,
            )
        )
        repo1.saveGoal(ReadingGoalSettings(minutesPerDay = 45, updatedAt = 120_000L))

        val repo2 = ExposedReadingStatsRepository(KomeliaDatabase(directory).app)
        val interruptedCount = repo2.markOpenCheckpointsInterrupted(nowUtcMs = 999_000L)
        assertEquals(1, interruptedCount)

        val sessions = repo2.observeSessions().first()
        assertEquals(2, sessions.size)
        val recovered = sessions.first { it.id == "sess-open" }
        assertEquals(END_REASON_INTERRUPTED, recovered.endReason)
        // Elapsed must never inflate to recovery timestamp
        assertEquals(60_000L, recovered.elapsedMs)
        assertEquals(999_000L, recovered.updatedAt)

        val completions = repo2.observeCompletions().first()
        assertEquals(listOf("completion:book-2:reader"), completions.map { it.id })

        val goal = repo2.observeGoal().first()
        assertEquals(45, goal.minutesPerDay)
    }
}
