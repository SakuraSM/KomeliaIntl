package snd.komelia.ui.reader.epub

import com.fleeksoft.ksoup.Ksoup
import snd.komelia.reader.ReaderAnnotation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class EpubChapterNavigationTest {
    @Test fun chapterLaunchRetainsTheAnchorWhileNormalizingTheResourcePath() {
        val time = Instant.fromEpochMilliseconds(1000)
        val request = chapterStartProgression(
            "https://reader.invalid/api/v1/books/book/resource/EPUB/chapter%202.xhtml#section-two", null, time)
        assertEquals("EPUB/chapter 2.xhtml", request.locator.href)
        assertEquals(listOf("section-two"), request.locator.locations?.fragment)
        assertEquals(0f, request.locator.locations?.progression)
        assertEquals(time, request.modified)
    }

    @Test fun selectingAChapterDoesNotMutateTheSavedLocator() {
        val time = Instant.fromEpochMilliseconds(1000)
        val saved = chapterStartProgression("original.xhtml", null, time)
        val selected = chapterStartProgression("next.xhtml", saved, Instant.fromEpochMilliseconds(2000))
        assertEquals("original.xhtml", saved.locator.href)
        assertEquals(time, saved.modified)
        assertEquals("next.xhtml", selected.locator.href)
    }

    @Test fun anchorPrefixUsesElementIdentityAndLeavesThePublicationIntact() {
        val chapter = Ksoup.parse("<p>Same</p><div>Before <span>inside</span><h2 id='target'>Same</h2><p>After</p></div>").body()
        val original = chapter.html()
        val prefix = epubPrefixBeforeElement(chapter, assertNotNull(chapter.getElementById("target")))
        assertEquals("SameBeforeinside", prefix.text().replace(Regex("\\s+"), ""))
        assertEquals(original, chapter.html())
    }

    @Test fun annotationStartProgressionRestoresSavedLocatorAndFallsBackSafely() {
        val time = Instant.fromEpochMilliseconds(2500)
        val withLocator = ReaderAnnotation(
            id = "ann-1",
            bookId = "book-1",
            chapterHref = "OEBPS/ch2.xhtml",
            quoteText = "风声会先于海浪抵达耳边",
            locatorJson = """
                {
                  "href": "http://127.0.0.1:25600/api/v1/books/book-1/resource/OEBPS/ch2.xhtml",
                  "type": "application/xhtml+xml",
                  "locations": {
                    "fragment": "para-3",
                    "progression": 0.42,
                    "position": 7,
                    "totalProgression": 0.25
                  }
                }
            """.trimIndent(),
            createdAt = 100L,
            updatedAt = 200L,
        )
        val restored = annotationStartProgression(withLocator, null, time)
        assertEquals("OEBPS/ch2.xhtml", restored.locator.href)
        assertEquals(listOf("para-3"), restored.locator.locations?.fragment)
        assertEquals(0.42f, restored.locator.locations?.progression)
        assertEquals(7, restored.locator.locations?.position)
        assertEquals(0.25f, restored.locator.locations?.totalProgression)
        assertEquals(time, restored.modified)

        val fallback = annotationStartProgression(
            withLocator.copy(chapterHref = "OEBPS/ch3.xhtml#top", locatorJson = "{invalid"),
            null,
            time,
        )
        assertEquals("OEBPS/ch3.xhtml", fallback.locator.href)
        assertEquals(listOf("top"), fallback.locator.locations?.fragment)
        assertEquals(0f, fallback.locator.locations?.progression)
    }
}
