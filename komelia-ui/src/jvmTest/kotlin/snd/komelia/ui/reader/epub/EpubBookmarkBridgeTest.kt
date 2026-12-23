package snd.komelia.ui.reader.epub

import kotlinx.coroutines.test.runTest
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.ReaderBookmark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EpubBookmarkBridgeTest {

    @Test
    fun supportsMultipleBookmarksPerChapterToggleAtSameLocationAndExplicitDelete() = runTest {
        val repo = InMemoryReaderBookmarkRepository()
        val controller = EpubBookmarkController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "星轨之海" },
            bookmarkRepository = repo,
        )

        val invalid = controller.toggleBookBookmark(EpubBookmarkToggleRequest(chapterHref = "#fragment"))
        assertEquals("noop", invalid.action)
        assertTrue(repo.getAllIncludingDeleted().isEmpty())

        val first = controller.toggleBookBookmark(
            EpubBookmarkToggleRequest(
                chapterHref = "http://127.0.0.1:25600/api/v1/books/book-1/resource/OEBPS/ch1.xhtml#p1",
                chapterTitle = "第一章",
                excerpt = "清晨海面泛起微光。",
                progression = 0.15,
                characterOffset = 1500L,
                engine = "komga",
            )
        )
        assertEquals("added", first.action)
        assertEquals(1, first.bookmarks.size)
        assertEquals("OEBPS/ch1.xhtml", first.bookmark?.chapterHref)

        // Different position in the same chapter creates a second bookmark
        val second = controller.toggleBookBookmark(
            EpubBookmarkToggleRequest(
                chapterHref = "OEBPS/ch1.xhtml",
                chapterTitle = "第一章",
                excerpt = "灯塔在雾中亮起。",
                progression = 0.78,
                characterOffset = 7800L,
                engine = "komga",
            )
        )
        assertEquals("added", second.action)
        assertEquals(2, second.bookmarks.size)

        // Near first position (within progression tolerance 0.015) toggles first off
        val toggledOff = controller.toggleBookBookmark(
            EpubBookmarkToggleRequest(
                chapterHref = "OEBPS/ch1.xhtml",
                chapterTitle = "第一章",
                progression = 0.155,
                characterOffset = 1550L,
                engine = "ttsu",
            )
        )
        assertEquals("removed", toggledOff.action)
        assertEquals(first.bookmark?.id, toggledOff.bookmark?.id)
        assertEquals(1, toggledOff.bookmarks.size)
        assertEquals(second.bookmark?.id, toggledOff.bookmarks.single().id)

        // Explicit delete removes remaining bookmark
        val remainingId = assertNotNull(toggledOff.bookmarks.firstOrNull()?.id)
        val afterDelete = controller.deleteBookBookmark(EpubBookmarkDeleteRequest(id = remainingId))
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun incognitoBookmarkControllerNeverReadsOrMutatesPersistentRepository() = runTest {
        val persistentRepo = InMemoryReaderBookmarkRepository(
            listOf(
                ReaderBookmark(
                    id = "existing-bm",
                    bookId = "book-1",
                    chapterHref = "ch1.xhtml",
                    progression = 0.2,
                    createdAt = 10L,
                    updatedAt = 10L,
                )
            )
        )
        val controller = EpubBookmarkController(
            bookIdProvider = { "book-1" },
            bookTitleProvider = { "星轨之海" },
            bookmarkRepository = persistentRepo,
            incognito = true,
        )

        assertTrue(controller.getBookBookmarks().isEmpty())

        val added = controller.toggleBookBookmark(
            EpubBookmarkToggleRequest(
                chapterHref = "ch2.xhtml",
                chapterTitle = "第二章",
                progression = 0.5,
                engine = "ttsu",
            )
        )
        assertEquals("added", added.action)
        assertEquals(1, added.bookmarks.size)
        assertEquals(listOf("existing-bm"), persistentRepo.getByBook("book-1").map { it.id })

        val removed = controller.toggleBookBookmark(
            EpubBookmarkToggleRequest(
                chapterHref = "ch2.xhtml",
                progression = 0.5,
                engine = "ttsu",
            )
        )
        assertEquals("removed", removed.action)
        assertTrue(removed.bookmarks.isEmpty())
        assertEquals(listOf("existing-bm"), persistentRepo.getByBook("book-1").map { it.id })
    }
}
