package snd.komelia.db.tables

import org.jetbrains.exposed.v1.core.Table

object ReaderAnnotationTable : Table("ReaderAnnotation") {
    val id = text("id")
    val bookId = text("book_id")
    val bookTitle = text("book_title")
    val bookAuthor = text("book_author")
    val chapterHref = text("chapter_href")
    val chapterTitle = text("chapter_title")
    val quoteText = text("quote_text")
    val noteText = text("note_text")
    val color = text("color")
    val style = text("style")
    val startCharacter = long("start_character")
    val endCharacter = long("end_character")
    val locatorJson = text("locator_json").nullable()
    val createdAt = long("created_at")
    val updatedAt = long("updated_at")
    val deletedAt = long("deleted_at").nullable()
    val syncVersion = long("sync_version")

    override val primaryKey = PrimaryKey(id)
}
