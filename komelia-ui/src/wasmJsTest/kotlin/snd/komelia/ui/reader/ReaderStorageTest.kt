package snd.komelia.ui.reader

import snd.komelia.db.reader.LocalStorageReaderBookmarkRepository
import snd.komelia.db.reader.LocalStorageReadingStatsRepository

import kotlinx.browser.localStorage
import kotlinx.coroutines.test.runTest
import org.w3c.dom.set
import snd.komelia.reader.END_REASON_ACTIVE_CHECKPOINT
import snd.komelia.reader.END_REASON_INTERRUPTED
import snd.komelia.reader.ReaderBookmark
import snd.komelia.reader.ReadingSessionRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderStorageTest {
    @Test
    fun failedImportRestoresPreviousValues() = runTest {
        val key = "readerBookmarks"
        val original = localStorage.getItem(key)
        try {
            localStorage[key] = "{}"
            val failure = runCatching {
                snd.komelia.db.reader.ReaderStorageTransaction.execute {
                    localStorage[key] = "changed"
                    error("interrupted")
                }
            }.exceptionOrNull()
            assertEquals("interrupted", failure?.message)
            assertEquals("{}", localStorage.getItem(key))
        } finally {
            if (original == null) localStorage.removeItem(key) else localStorage[key] = original
        }
    }

    @Test
    fun reopenPreservesTombstonesAndInterruptsCheckpointsOnlyOnce() = runTest {
        val saved = listOf("readerBookmarks", "readingSessions").associateWith { localStorage.getItem(it) }
        try {
            saved.keys.forEach { localStorage.removeItem(it) }
            val bookmark = ReaderBookmark("id", "book", chapterHref = "a.xhtml", createdAt = 1, updatedAt = 1)
            LocalStorageReaderBookmarkRepository().upsert(bookmark)
            val reopened = LocalStorageReaderBookmarkRepository()
            assertEquals("id", reopened.getByBook("book").single().id)
            assertTrue(reopened.getByBook("other").isEmpty())
            reopened.delete("book", "id")
            val deleted = LocalStorageReaderBookmarkRepository()
            assertTrue(deleted.getAll().isEmpty())
            assertNotNull(deleted.getAllIncludingDeleted().single().deletedAt)

            LocalStorageReadingStatsRepository().upsertSession(
                ReadingSessionRecord(
                    "s", "book", startUtcMs = 0, endUtcMs = 30000, elapsedMs = 30000,
                    localDate = "1970-01-01", endReason = END_REASON_ACTIVE_CHECKPOINT,
                    createdAt = 0, updatedAt = 30000,
                )
            )
            assertEquals(1, LocalStorageReadingStatsRepository().markOpenCheckpointsInterrupted(40000))
            val recovered = LocalStorageReadingStatsRepository()
            assertEquals(0, recovered.markOpenCheckpointsInterrupted(50000))
            val session = recovered.getAllSessions().single()
            assertEquals(END_REASON_INTERRUPTED, session.endReason)
            assertEquals(30000L, session.elapsedMs)
        } finally {
            saved.forEach { (key, value) ->
                if (value == null) localStorage.removeItem(key) else localStorage[key] = value
            }
        }
    }
}
