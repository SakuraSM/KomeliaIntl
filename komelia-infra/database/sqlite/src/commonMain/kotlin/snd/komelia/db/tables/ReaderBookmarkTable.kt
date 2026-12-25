package snd.komelia.db.tables

import org.jetbrains.exposed.v1.core.Table

object ReaderBookmarkTable : Table("ReaderBookmark") {
    val id = text("id")
    val bookId = text("book_id")
    val bookTitle = text("book_title")
    val chapterHref = text("chapter_href")
    val chapterTitle = text("chapter_title")
    val label = text("label")
    val excerpt = text("excerpt")
    val progression = double("progression").nullable()
    val characterOffset = long("character_offset")
    val locatorJson = text("locator_json").nullable()
    val engine = text("engine")
    val createdAt = long("created_at")
    val updatedAt = long("updated_at")
    val deletedAt = long("deleted_at").nullable()
    val syncVersion = long("sync_version")

    override val primaryKey = PrimaryKey(id)
}
