package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.upsert
import snd.komelia.db.ExposedRepository
import snd.komelia.db.tables.ReaderBookmarkTable
import snd.komelia.reader.ReaderBookmark
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.normalizeAnnotationChapterHref
import kotlin.time.Clock

class ExposedReaderBookmarkRepository(
    database: Database,
) : ExposedRepository(database), ReaderBookmarkRepository {
    private val changes = MutableStateFlow(0L)

    override fun observeByBook(bookId: String): Flow<List<ReaderBookmark>> {
        return changes.map { getByBook(bookId) }
    }

    override suspend fun getByBook(bookId: String): List<ReaderBookmark> {
        return transaction {
            ReaderBookmarkTable.selectAll()
                .where {
                    ReaderBookmarkTable.bookId.eq(bookId) and ReaderBookmarkTable.deletedAt.isNull()
                }
                .orderBy(
                    ReaderBookmarkTable.createdAt to SortOrder.DESC,
                    ReaderBookmarkTable.id to SortOrder.ASC,
                )
                .map { it.toReaderBookmark() }
        }
    }

    override fun observeAll(): Flow<List<ReaderBookmark>> {
        return changes.map { getAll() }
    }

    override suspend fun getAll(): List<ReaderBookmark> {
        return transaction {
            ReaderBookmarkTable.selectAll()
                .where { ReaderBookmarkTable.deletedAt.isNull() }
                .orderBy(
                    ReaderBookmarkTable.createdAt to SortOrder.DESC,
                    ReaderBookmarkTable.id to SortOrder.ASC,
                )
                .map { it.toReaderBookmark() }
        }
    }

    override suspend fun getAllIncludingDeleted(): List<ReaderBookmark> {
        return transaction {
            ReaderBookmarkTable.selectAll()
                .orderBy(
                    ReaderBookmarkTable.bookId to SortOrder.ASC,
                    ReaderBookmarkTable.createdAt to SortOrder.ASC,
                    ReaderBookmarkTable.id to SortOrder.ASC,
                )
                .map { it.toReaderBookmark() }
        }
    }

    override suspend fun upsert(bookmark: ReaderBookmark) {
        transaction {
            val normalizedHref = normalizeAnnotationChapterHref(bookmark.chapterHref)
            val existing = ReaderBookmarkTable.selectAll()
                .where { ReaderBookmarkTable.id.eq(bookmark.id) }
                .limit(1)
                .firstOrNull()
            val resolvedTitle = bookmark.bookTitle.ifBlank {
                existing?.get(ReaderBookmarkTable.bookTitle).orEmpty()
            }
            val resolvedCreatedAt = existing?.get(ReaderBookmarkTable.createdAt) ?: bookmark.createdAt
            val nextVersion = if (existing == null) {
                bookmark.syncVersion.coerceAtLeast(1L)
            } else {
                maxOf(existing[ReaderBookmarkTable.syncVersion], bookmark.syncVersion) + 1L
            }

            ReaderBookmarkTable.upsert {
                it[id] = bookmark.id
                it[bookId] = bookmark.bookId
                it[bookTitle] = resolvedTitle
                it[chapterHref] = normalizedHref
                it[chapterTitle] = bookmark.chapterTitle
                it[label] = bookmark.label
                it[excerpt] = bookmark.excerpt
                it[progression] = bookmark.progression
                it[characterOffset] = bookmark.characterOffset
                it[locatorJson] = bookmark.locatorJson
                it[engine] = bookmark.engine
                it[createdAt] = resolvedCreatedAt
                it[updatedAt] = bookmark.updatedAt
                it[deletedAt] = null
                it[syncVersion] = nextVersion
            }
        }
        changes.value += 1
    }

    override suspend fun upsertRaw(bookmark: ReaderBookmark) {
        transaction {
            val normalizedHref = normalizeAnnotationChapterHref(bookmark.chapterHref)
            ReaderBookmarkTable.upsert {
                it[id] = bookmark.id
                it[bookId] = bookmark.bookId
                it[bookTitle] = bookmark.bookTitle
                it[chapterHref] = normalizedHref
                it[chapterTitle] = bookmark.chapterTitle
                it[label] = bookmark.label
                it[excerpt] = bookmark.excerpt
                it[progression] = bookmark.progression
                it[characterOffset] = bookmark.characterOffset
                it[locatorJson] = bookmark.locatorJson
                it[engine] = bookmark.engine
                it[createdAt] = bookmark.createdAt
                it[updatedAt] = bookmark.updatedAt
                it[deletedAt] = bookmark.deletedAt
                it[syncVersion] = bookmark.syncVersion.coerceAtLeast(1L)
            }
        }
        changes.value += 1
    }

    override suspend fun delete(bookId: String, bookmarkId: String) {
        val changed = transaction {
            val existing = ReaderBookmarkTable.selectAll()
                .where {
                    (ReaderBookmarkTable.bookId.eq(bookId)) and
                        (ReaderBookmarkTable.id.eq(bookmarkId)) and
                        ReaderBookmarkTable.deletedAt.isNull()
                }
                .limit(1)
                .firstOrNull()
                ?: return@transaction false

            val now = Clock.System.now().toEpochMilliseconds()
            val deletedTs = maxOf(now, existing[ReaderBookmarkTable.updatedAt])
            ReaderBookmarkTable.update(
                where = {
                    (ReaderBookmarkTable.bookId.eq(bookId)) and
                        (ReaderBookmarkTable.id.eq(bookmarkId)) and
                        ReaderBookmarkTable.deletedAt.isNull()
                }
            ) {
                it[deletedAt] = deletedTs
                it[updatedAt] = deletedTs
                it[syncVersion] = existing[ReaderBookmarkTable.syncVersion] + 1L
            } > 0
        }
        if (changed) changes.value += 1
    }

    override suspend fun deleteAllForBook(bookId: String) {
        val changed = transaction {
            val now = Clock.System.now().toEpochMilliseconds()
            val activeRows = ReaderBookmarkTable.selectAll()
                .where {
                    ReaderBookmarkTable.bookId.eq(bookId) and ReaderBookmarkTable.deletedAt.isNull()
                }
                .toList()
            if (activeRows.isEmpty()) return@transaction false

            for (row in activeRows) {
                val rowId = row[ReaderBookmarkTable.id]
                val deletedTs = maxOf(now, row[ReaderBookmarkTable.updatedAt])
                ReaderBookmarkTable.update(where = { ReaderBookmarkTable.id.eq(rowId) }) {
                    it[deletedAt] = deletedTs
                    it[updatedAt] = deletedTs
                    it[syncVersion] = row[ReaderBookmarkTable.syncVersion] + 1L
                }
            }
            true
        }
        if (changed) changes.value += 1
    }

    private fun ResultRow.toReaderBookmark(): ReaderBookmark {
        return ReaderBookmark(
            id = this[ReaderBookmarkTable.id],
            bookId = this[ReaderBookmarkTable.bookId],
            bookTitle = this[ReaderBookmarkTable.bookTitle],
            chapterHref = this[ReaderBookmarkTable.chapterHref],
            chapterTitle = this[ReaderBookmarkTable.chapterTitle],
            label = this[ReaderBookmarkTable.label],
            excerpt = this[ReaderBookmarkTable.excerpt],
            progression = this[ReaderBookmarkTable.progression],
            characterOffset = this[ReaderBookmarkTable.characterOffset],
            locatorJson = this[ReaderBookmarkTable.locatorJson],
            engine = this[ReaderBookmarkTable.engine],
            createdAt = this[ReaderBookmarkTable.createdAt],
            updatedAt = this[ReaderBookmarkTable.updatedAt],
            deletedAt = this[ReaderBookmarkTable.deletedAt],
            syncVersion = this[ReaderBookmarkTable.syncVersion],
        )
    }
}
