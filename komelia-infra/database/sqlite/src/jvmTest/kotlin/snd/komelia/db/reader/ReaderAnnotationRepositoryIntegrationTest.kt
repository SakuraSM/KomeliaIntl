package snd.komelia.db.reader

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import snd.komelia.db.KomeliaDatabase
import snd.komelia.db.migrations.AppMigrations
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import java.sql.DriverManager
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderAnnotationRepositoryIntegrationTest {

    @Test
    fun v22MigrationAppliesCleanlyOverV21() {
        val directory = createTempDirectory("komelia-annotation-v22").toString()
        val url = "jdbc:sqlite:$directory/komelia.sqlite"
        Flyway.configure().dataSource(url, null, null).resourceProvider(AppMigrations())
            .javaMigrationClassProvider(AppMigrations()).target("21").load().migrate()

        val result = Flyway.configure().dataSource(url, null, null).resourceProvider(AppMigrations())
            .javaMigrationClassProvider(AppMigrations()).target("22").load().migrate()
        assertEquals("22", result.targetSchemaVersion)
    }

    @Test
    fun v25MigrationPreservesExistingV22AnnotationsAndSupportsGlobalQueries(): Unit = runBlocking {
        val directory = createTempDirectory("komelia-annotation-v25").toString()
        val url = "jdbc:sqlite:$directory/komelia.sqlite"
        Flyway.configure().dataSource(url, null, null).resourceProvider(AppMigrations())
            .javaMigrationClassProvider(AppMigrations()).target("22").load().migrate()

        DriverManager.getConnection(url).use { conn ->
            conn.createStatement().use { stmt ->
                stmt.executeUpdate(
                    """
                    INSERT INTO ReaderAnnotation
                    (id, book_id, chapter_href, chapter_title, quote_text, note_text, color, style, start_character, end_character, locator_json, created_at, updated_at)
                    VALUES ('legacy-v22', 'book-old', 'OEBPS/ch1.xhtml', '序章', '旧版本划线', '旧版本笔记', '#facc15', 'highlight', 10, 15, NULL, 1000, 1000)
                    """.trimIndent()
                )
            }
        }

        val result = Flyway.configure().dataSource(url, null, null).resourceProvider(AppMigrations())
            .javaMigrationClassProvider(AppMigrations()).load().migrate()
        assertEquals("25", result.targetSchemaVersion)

        val repo = ExposedReaderAnnotationRepository(KomeliaDatabase(directory).app)
        val all = repo.observeAll().first()
        assertEquals(listOf("legacy-v22"), all.map { it.id })
        assertEquals("旧版本划线", all.single().quoteText)
        assertEquals(1L, all.single().syncVersion)

        repo.delete("book-old", "legacy-v22")
        assertTrue(repo.getAll().isEmpty())
        val withDeleted = repo.getAllIncludingDeleted()
        assertEquals(1, withDeleted.size)
        assertNotNull(withDeleted.single().deletedAt)
    }

    @Test
    fun upsertUpdateObserveAndDeleteAnnotationsPersistAcrossReopen() = runBlocking {
        val directory = createTempDirectory("komelia-annotation-crud").toString()
        val repo1 = ExposedReaderAnnotationRepository(KomeliaDatabase(directory).app)

        val first = ReaderAnnotation(
            id = "ann-1",
            bookId = "book-a",
            chapterHref = "/api/v1/books/book-a/resource/OEBPS/ch1.xhtml#p1",
            chapterTitle = "第一章",
            quoteText = "海风吹过灯塔",
            noteText = "第一段印象",
            color = "#4ade80",
            style = ReaderAnnotationStyle.WAVY,
            startCharacter = 120L,
            endCharacter = 126L,
            locatorJson = """{"href":"OEBPS/ch1.xhtml"}""",
            createdAt = 1000L,
            updatedAt = 1000L,
        )
        val second = ReaderAnnotation(
            id = "ann-2",
            bookId = "book-a",
            chapterHref = "OEBPS/ch1.xhtml",
            chapterTitle = "第一章",
            quoteText = "潮汐记录着时间",
            noteText = "",
            color = "#60a5fa",
            style = ReaderAnnotationStyle.UNDERLINE,
            startCharacter = 40L,
            endCharacter = 47L,
            createdAt = 1100L,
            updatedAt = 1100L,
        )
        val otherBook = ReaderAnnotation(
            id = "ann-3",
            bookId = "book-b",
            chapterHref = "OEBPS/ch2.xhtml",
            chapterTitle = "第二章",
            quoteText = "星轨之海",
            createdAt = 1200L,
            updatedAt = 1200L,
        )

        repo1.upsert(first)
        repo1.upsert(second)
        repo1.upsert(otherBook)

        val observed = repo1.observeByBook("book-a").first()
        assertEquals(listOf("ann-2", "ann-1"), observed.map { it.id })
        assertEquals("OEBPS/ch1.xhtml", observed[1].chapterHref)
        assertEquals(ReaderAnnotationStyle.WAVY, observed[1].style)

        repo1.upsert(first.copy(noteText = "修订后的笔记", style = ReaderAnnotationStyle.HIGHLIGHT, updatedAt = 2000L))

        val repo2 = ExposedReaderAnnotationRepository(KomeliaDatabase(directory).app)
        val reloaded = repo2.getByBook("book-a")
        assertEquals("修订后的笔记", reloaded.first { it.id == "ann-1" }.noteText)
        assertEquals(ReaderAnnotationStyle.HIGHLIGHT, reloaded.first { it.id == "ann-1" }.style)
        assertEquals(listOf("ann-3"), repo2.getByBook("book-b").map { it.id })

        repo2.delete("book-a", "ann-2")
        assertEquals(listOf("ann-1"), repo2.observeByBook("book-a").first().map { it.id })

        repo2.deleteAllForBook("book-b")
        assertTrue(repo2.getByBook("book-b").isEmpty())
    }
}
