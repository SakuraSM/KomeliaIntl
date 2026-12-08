package snd.komelia.ui.reader.epub

import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.convertLegacyTtsuAnnotations
import snd.komelia.reader.formatAnnotationsAsMarkdown
import snd.komelia.reader.normalizeAnnotationChapterHref
import snd.komelia.settings.model.TtsuAnnotation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderAnnotationExportTest {

    @Test
    fun normalizeChapterHrefAlignsTtuAndKomgaResourceUrls() {
        assertEquals(
            "OEBPS/Text/chapter01.xhtml",
            normalizeAnnotationChapterHref("OEBPS/Text/chapter01.xhtml#heading-1")
        )
        assertEquals(
            "OEBPS/Text/chapter01.xhtml",
            normalizeAnnotationChapterHref("http://127.0.0.1:25600/api/v1/books/book-1/resource/OEBPS/Text/chapter01.xhtml#sec")
        )
        assertEquals(
            "chapter02.xhtml",
            normalizeAnnotationChapterHref("https://komga.local/api/v1/books/id/resource/chapter02.xhtml")
        )
    }

    @Test
    fun formatAnnotationsAsMarkdownGroupsByChapterAndPreservesQuotesAndNotes() {
        val md = formatAnnotationsAsMarkdown(
            bookTitle = "星轨之海",
            author = "林雾",
            annotations = listOf(
                ReaderAnnotation(
                    id = "2",
                    bookId = "b1",
                    chapterHref = "ch2.xhtml",
                    chapterTitle = "第二章 归航",
                    quoteText = "长夜尽头总有灯火",
                    noteText = "",
                    startCharacter = 300,
                    endCharacter = 308,
                    createdAt = 2,
                    updatedAt = 2,
                ),
                ReaderAnnotation(
                    id = "1",
                    bookId = "b1",
                    chapterHref = "ch1.xhtml",
                    chapterTitle = "第一章 潮汐",
                    quoteText = "群星像砂砾一样铺在海面上\n远处传来轮船的汽笛声",
                    noteText = "开篇意象很沉静",
                    color = "#60a5fa",
                    style = ReaderAnnotationStyle.WAVY,
                    startCharacter = 50,
                    endCharacter = 72,
                    createdAt = 1,
                    updatedAt = 1,
                ),
            ),
        )

        assertTrue(md.startsWith("# 星轨之海\n\n林雾\n\n共 2 条划线/笔记"))
        assertTrue(md.indexOf("## 第一章 潮汐") < md.indexOf("## 第二章 归航"))
        assertTrue(md.contains("> 群星像砂砾一样铺在海面上\n> 远处传来轮船的汽笛声"))
        assertTrue(md.contains("- 笔记：开篇意象很沉静"))
        assertTrue(md.contains("> 长夜尽头总有灯火"))
        assertFalse(md.contains("undefined"))
    }

    @Test
    fun convertLegacyTtsuAnnotationsDeduplicatesExistingIds() {
        val legacy = listOf(
            TtsuAnnotation(
                id = "old-1",
                bookId = "book-1",
                chapterReference = "OEBPS/ch1.xhtml#anchor",
                chapterIndex = 0,
                startCharacter = 10,
                endCharacter = 20,
                text = "旧高亮文本",
                color = "#facc15",
                createdAt = 100L,
                updatedAt = 100L,
            ),
            TtsuAnnotation(
                id = "already-migrated",
                bookId = "book-1",
                chapterReference = "OEBPS/ch2.xhtml",
                chapterIndex = 1,
                startCharacter = 30,
                endCharacter = 40,
                text = "已导入",
                color = "#facc15",
                createdAt = 200L,
                updatedAt = 200L,
            ),
        )

        val converted = convertLegacyTtsuAnnotations("book-1", legacy, existingIds = setOf("already-migrated"))
        assertEquals(1, converted.size)
        assertEquals("old-1", converted[0].id)
        assertEquals("OEBPS/ch1.xhtml", converted[0].chapterHref)
        assertEquals("旧高亮文本", converted[0].quoteText)
        assertEquals(ReaderAnnotationStyle.HIGHLIGHT, converted[0].style)
    }
}
