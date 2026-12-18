package snd.komelia.reader

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderBookmarkTest {

    @Test
    fun matchesLocationRespectsChapterProgressionAndOffsetTolerances() {
        val bookmark = ReaderBookmark(
            id = "bm-1",
            bookId = "book-1",
            chapterHref = "/api/v1/books/book-1/resource/OEBPS/ch1.xhtml#anchor",
            progression = 0.50,
            characterOffset = 1000L,
            createdAt = 10L,
            updatedAt = 10L,
        )

        assertTrue(matchesBookmarkLocation(bookmark, "OEBPS/ch1.xhtml", 0.51, 1005L))
        assertFalse(matchesBookmarkLocation(bookmark, "OEBPS/ch1.xhtml", 0.60, 1005L))
        assertFalse(matchesBookmarkLocation(bookmark, "OEBPS/ch2.xhtml", 0.50, 1000L))
        assertTrue(matchesBookmarkLocation(bookmark, "OEBPS/ch1.xhtml", null, 1050L))
        assertFalse(matchesBookmarkLocation(bookmark, "OEBPS/ch1.xhtml", null, 1200L))

        val deleted = bookmark.copy(deletedAt = 99L)
        assertFalse(matchesBookmarkLocation(deleted, "OEBPS/ch1.xhtml", 0.50, 1000L))
    }

    @Test
    fun inMemoryBookmarkRepositorySoftDeletesAndPreservesTombstones() = runTest {
        val repo = InMemoryReaderBookmarkRepository()
        val first = ReaderBookmark(
            id = "bm-1",
            bookId = "book-1",
            bookTitle = "三体",
            chapterHref = "OEBPS/ch1.xhtml",
            label = "书签 1",
            createdAt = 100L,
            updatedAt = 100L,
        )
        val second = ReaderBookmark(
            id = "bm-2",
            bookId = "book-1",
            bookTitle = "三体",
            chapterHref = "OEBPS/ch2.xhtml",
            label = "书签 2",
            createdAt = 200L,
            updatedAt = 200L,
        )

        repo.upsert(first)
        repo.upsert(second)
        assertEquals(listOf("bm-2", "bm-1"), repo.observeByBook("book-1").first().map { it.id })

        repo.delete("book-1", "bm-1")
        assertEquals(listOf("bm-2"), repo.getByBook("book-1").map { it.id })
        assertEquals(listOf("bm-2"), repo.observeAll().first().map { it.id })
        val allWithDeleted = repo.getAllIncludingDeleted()
        assertEquals(2, allWithDeleted.size)
        assertTrue(allWithDeleted.first { it.id == "bm-1" }.deletedAt != null)
    }
}
