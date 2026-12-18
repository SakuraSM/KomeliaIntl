package snd.komelia.ui.study

import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class NotesHubFilterTest {
    private val sample = listOf(
        ReaderAnnotation(
            id = "a1",
            bookId = "b1",
            bookTitle = "三体",
            chapterHref = "ch1.xhtml",
            chapterTitle = "科学边界",
            quoteText = "给岁月以文明",
            noteText = "经典名句",
            color = "#facc15",
            style = ReaderAnnotationStyle.HIGHLIGHT,
            createdAt = 10L,
            updatedAt = 30L,
        ),
        ReaderAnnotation(
            id = "a2",
            bookId = "b1",
            bookTitle = "三体",
            chapterHref = "ch2.xhtml",
            chapterTitle = "红岸",
            quoteText = "不要回答",
            noteText = "",
            color = "#60a5fa",
            style = ReaderAnnotationStyle.UNDERLINE,
            createdAt = 20L,
            updatedAt = 20L,
        ),
        ReaderAnnotation(
            id = "a3",
            bookId = "b2",
            bookTitle = "",
            chapterHref = "ch1.xhtml",
            chapterTitle = "Arrakis",
            quoteText = "Fear is the mind-killer",
            noteText = "Litany against fear",
            color = "#4ade80",
            style = ReaderAnnotationStyle.WAVY,
            createdAt = 15L,
            updatedAt = 40L,
        ),
        ReaderAnnotation(
            id = "a4",
            bookId = "b2",
            chapterHref = "ch1.xhtml",
            quoteText = "已删除划线",
            createdAt = 1L,
            updatedAt = 50L,
            deletedAt = 50L,
        ),
    )

    @Test
    fun filtersByQueryBookColorStyleAndNotesOnlyIgnoringDeleted() {
        val titles = mapOf("b2" to "Dune")
        assertEquals(listOf("a1", "a2", "a3"), filterNotesHubAnnotations(sample, NotesHubFilterState(), titles).map { it.id })

        assertEquals(
            listOf("a3"),
            filterNotesHubAnnotations(sample, NotesHubFilterState(query = "DUNE"), titles).map { it.id },
        )
        assertEquals(
            listOf("a1"),
            filterNotesHubAnnotations(sample, NotesHubFilterState(query = "名句"), titles).map { it.id },
        )
        assertEquals(
            listOf("a1", "a3"),
            filterNotesHubAnnotations(sample, NotesHubFilterState(notesOnly = true), titles).map { it.id },
        )
        assertEquals(
            listOf("a2"),
            filterNotesHubAnnotations(
                sample,
                NotesHubFilterState(bookId = "b1", color = "#60A5FA", style = ReaderAnnotationStyle.UNDERLINE),
                titles,
            ).map { it.id },
        )
    }

    @Test
    fun extractsBookOptionsSortedByCountDescendingThenTitle() {
        val options = extractNotesHubBooks(sample, mapOf("b2" to "Dune"))
        assertEquals(
            listOf(
                NotesHubBookOption("b1", "三体", 2),
                NotesHubBookOption("b2", "Dune", 1),
            ),
            options,
        )
    }
}
