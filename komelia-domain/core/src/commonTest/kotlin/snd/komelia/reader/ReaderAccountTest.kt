package snd.komelia.reader

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderAccountTest {
    @Test
    fun identicalBookAndRecordIdsAreIndependentAndExportsStayPortable() = runTest {
        val notes = InMemoryReaderAnnotationRepository()
        val marks = InMemoryReaderBookmarkRepository()
        val stats = InMemoryReadingStatsRepository()
        val note = ReaderAnnotation("id", "book", "a.xhtml", quoteText = "old", createdAt = 1, updatedAt = 1)
        notes.upsert(note)
        val owner = readerAccountPrefix("https://one.invalid/library/", "u")
        assertEquals(owner, readerAccountPrefix("https://one.invalid/library", "u"))
        val others = listOf(
            readerAccountPrefix("https://one.invalid/library", "u2"),
            readerAccountPrefix("https://two.invalid/library", "u"),
            readerAccountPrefix("https://one.invalid/other", "u"),
        )
        val a = AccountReaderAnnotationRepository(notes, owner)
        val b = AccountReaderBookmarkRepository(marks, owner)
        val c = AccountReadingStatsRepository(stats, owner)
        assertTrue(a.getAll().isEmpty())
        a.upsert(note.copy(quoteText = "mine"))
        b.upsert(ReaderBookmark("id", "book", chapterHref = "a.xhtml", createdAt = 1, updatedAt = 1))
        c.saveGoal(ReadingGoalSettings(minutesPerDay = 42, updatedAt = 1))
        c.upsertCompletion(ReadingCompletionRecord("id", "book", completedAt = 1, localDate = "1970-01-01", updatedAt = 1))
        c.upsertSession(ReadingSessionRecord("id", "book", startUtcMs = 1, endUtcMs = 4, elapsedMs = 3,
            localDate = "1970-01-01", createdAt = 1, updatedAt = 4))
        for (other in others) {
            val oa = AccountReaderAnnotationRepository(notes, other)
            val ob = AccountReaderBookmarkRepository(marks, other)
            val oc = AccountReadingStatsRepository(stats, other)
            assertTrue(oa.observeAll().first().isEmpty())
            assertTrue(ob.observeByBook("book").first().isEmpty())
            assertEquals(0, exportReaderDataBackup(oa, ob, oc).sessions.size)
            assertTrue(oc.observeCompletions().first().isEmpty())
            assertEquals(30, oc.getGoal().minutesPerDay)
            oa.upsertRaw(note.copy(quoteText = "other"))
            oa.deleteAllForBook("book")
            ob.delete("book", "id")
        }
        val backup = exportReaderDataBackup(a, b, c)
        assertFalse(encodeReaderDataBackup(backup).contains("one.invalid"))
        assertEquals("mine", backup.annotations.single().quoteText)
        assertEquals("id", backup.bookmarks.single().id)
        assertEquals(42, backup.goal?.minutesPerDay)
        assertEquals("id", backup.sessions.single().id)
        assertEquals("id", backup.completions.single().id)
        val legacy = exportReaderDataBackup(notes, marks, stats).unassignedRecords()
        assertEquals("old", legacy.annotations.single().quoteText)
        assertTrue(legacy.bookmarks.isEmpty() && legacy.sessions.isEmpty() && legacy.completions.isEmpty())
        assertEquals(null, legacy.goal)
        val legacyPreview = previewReaderDataBackup(
            envelope = legacy,
            annotationRepository = a,
            bookmarkRepository = b,
            statsRepository = InMemoryReadingStatsRepository(
                initialGoals = listOf(ReadingGoalSettings(minutesPerDay = 60, updatedAt = 10L))
            ),
        )
        assertTrue(legacyPreview.conflicts.none { it.key.type == BackupItemType.GOAL })
    }

    @Test
    fun accountPrefixHandlesBlankTrailingSlashAndMalformedUrls() {
        val local = readerAccountPrefix("   ", "u1")
        assertTrue(local.contains(":5:local"))
        assertEquals(
            readerAccountPrefix("https://one.invalid/library/", "u1"),
            readerAccountPrefix("https://one.invalid/library", "u1"),
        )
        val malformed = readerAccountPrefix("not a valid url://[broken/", "u1")
        assertTrue(malformed.isNotBlank())
        assertEquals(malformed, readerAccountPrefix("not a valid url://[broken", "u1"))
    }
}
