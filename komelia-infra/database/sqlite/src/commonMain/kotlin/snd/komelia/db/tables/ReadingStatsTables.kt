package snd.komelia.db.tables

import org.jetbrains.exposed.v1.core.Table

object ReadingSessionTable : Table("ReadingSessionRecord") {
    val id = text("id")
    val bookId = text("book_id")
    val bookTitle = text("book_title")
    val readerKind = text("reader_kind")
    val startUtcMs = long("start_utc_ms")
    val endUtcMs = long("end_utc_ms")
    val elapsedMs = long("elapsed_ms")
    val localDate = text("local_date")
    val timezoneId = text("timezone_id")
    val offsetMinutes = integer("offset_minutes")
    val endReason = text("end_reason")
    val createdAt = long("created_at")
    val updatedAt = long("updated_at")
    val deletedAt = long("deleted_at").nullable()
    val syncVersion = long("sync_version")

    override val primaryKey = PrimaryKey(id)
}

object ReadingCompletionTable : Table("ReadingCompletionRecord") {
    val id = text("id")
    val bookId = text("book_id")
    val bookTitle = text("book_title")
    val completedAt = long("completed_at")
    val localDate = text("local_date")
    val completionSource = text("source")
    val updatedAt = long("updated_at")
    val deletedAt = long("deleted_at").nullable()
    val syncVersion = long("sync_version")

    override val primaryKey = PrimaryKey(id)
}

object ReadingGoalTable : Table("ReadingGoalSettings") {
    val scopeId = text("scope_id")
    val minutesPerDay = integer("minutes_per_day")
    val updatedAt = long("updated_at")
    val syncVersion = long("sync_version")

    override val primaryKey = PrimaryKey(scopeId)
}
