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
import snd.komelia.db.tables.ReaderAnnotationTable
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.normalizeAnnotationChapterHref
import kotlin.time.Clock

class ExposedReaderAnnotationRepository(
    database: Database,
) : ExposedRepository(database), ReaderAnnotationRepository {
    private val changes = MutableStateFlow(0L)

    override fun observeByBook(bookId: String): Flow<List<ReaderAnnotation>> {
        return changes.map { getByBook(bookId) }
    }

    override suspend fun getByBook(bookId: String): List<ReaderAnnotation> {
        return transaction {
            ReaderAnnotationTable.selectAll()
                .where {
                    ReaderAnnotationTable.bookId.eq(bookId) and ReaderAnnotationTable.deletedAt.isNull()
                }
                .orderBy(
                    ReaderAnnotationTable.startCharacter to SortOrder.ASC,
                    ReaderAnnotationTable.createdAt to SortOrder.ASC,
                    ReaderAnnotationTable.id to SortOrder.ASC,
                )
                .map { it.toReaderAnnotation() }
        }
    }

    override fun observeAll(): Flow<List<ReaderAnnotation>> {
        return changes.map { getAll() }
    }

    override suspend fun getAll(): List<ReaderAnnotation> {
        return transaction {
            ReaderAnnotationTable.selectAll()
                .where { ReaderAnnotationTable.deletedAt.isNull() }
                .orderBy(
                    ReaderAnnotationTable.updatedAt to SortOrder.DESC,
                    ReaderAnnotationTable.createdAt to SortOrder.DESC,
                    ReaderAnnotationTable.id to SortOrder.ASC,
                )
                .map { it.toReaderAnnotation() }
        }
    }

    override suspend fun getAllIncludingDeleted(): List<ReaderAnnotation> {
        return transaction {
            ReaderAnnotationTable.selectAll()
                .orderBy(
                    ReaderAnnotationTable.bookId to SortOrder.ASC,
                    ReaderAnnotationTable.startCharacter to SortOrder.ASC,
                    ReaderAnnotationTable.createdAt to SortOrder.ASC,
                    ReaderAnnotationTable.id to SortOrder.ASC,
                )
                .map { it.toReaderAnnotation() }
        }
    }

    override suspend fun upsert(annotation: ReaderAnnotation) {
        transaction {
            val normalizedHref = normalizeAnnotationChapterHref(annotation.chapterHref)
            val colorValue = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR }
            val existing = ReaderAnnotationTable.selectAll()
                .where { ReaderAnnotationTable.id.eq(annotation.id) }
                .limit(1)
                .firstOrNull()
            val resolvedTitle = annotation.bookTitle.ifBlank {
                existing?.get(ReaderAnnotationTable.bookTitle).orEmpty()
            }
            val resolvedAuthor = annotation.bookAuthor.ifBlank {
                existing?.get(ReaderAnnotationTable.bookAuthor).orEmpty()
            }
            val resolvedCreatedAt = existing?.get(ReaderAnnotationTable.createdAt) ?: annotation.createdAt
            val nextVersion = if (existing == null) {
                annotation.syncVersion.coerceAtLeast(1L)
            } else {
                maxOf(existing[ReaderAnnotationTable.syncVersion], annotation.syncVersion) + 1L
            }

            ReaderAnnotationTable.upsert {
                it[id] = annotation.id
                it[bookId] = annotation.bookId
                it[bookTitle] = resolvedTitle
                it[bookAuthor] = resolvedAuthor
                it[chapterHref] = normalizedHref
                it[chapterTitle] = annotation.chapterTitle
                it[quoteText] = annotation.quoteText
                it[noteText] = annotation.noteText
                it[color] = colorValue
                it[style] = annotation.style.wireValue
                it[startCharacter] = annotation.startCharacter
                it[endCharacter] = annotation.endCharacter
                it[locatorJson] = annotation.locatorJson
                it[createdAt] = resolvedCreatedAt
                it[updatedAt] = annotation.updatedAt
                it[deletedAt] = null
                it[syncVersion] = nextVersion
            }
        }
        changes.value += 1
    }

    override suspend fun upsertRaw(annotation: ReaderAnnotation) {
        transaction {
            val normalizedHref = normalizeAnnotationChapterHref(annotation.chapterHref)
            val colorValue = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR }
            ReaderAnnotationTable.upsert {
                it[id] = annotation.id
                it[bookId] = annotation.bookId
                it[bookTitle] = annotation.bookTitle
                it[bookAuthor] = annotation.bookAuthor
                it[chapterHref] = normalizedHref
                it[chapterTitle] = annotation.chapterTitle
                it[quoteText] = annotation.quoteText
                it[noteText] = annotation.noteText
                it[color] = colorValue
                it[style] = annotation.style.wireValue
                it[startCharacter] = annotation.startCharacter
                it[endCharacter] = annotation.endCharacter
                it[locatorJson] = annotation.locatorJson
                it[createdAt] = annotation.createdAt
                it[updatedAt] = annotation.updatedAt
                it[deletedAt] = annotation.deletedAt
                it[syncVersion] = annotation.syncVersion.coerceAtLeast(1L)
            }
        }
        changes.value += 1
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        val changed = transaction {
            val existing = ReaderAnnotationTable.selectAll()
                .where {
                    (ReaderAnnotationTable.bookId.eq(bookId)) and
                        (ReaderAnnotationTable.id.eq(annotationId)) and
                        ReaderAnnotationTable.deletedAt.isNull()
                }
                .limit(1)
                .firstOrNull()
                ?: return@transaction false

            val now = Clock.System.now().toEpochMilliseconds()
            val deletedTs = maxOf(now, existing[ReaderAnnotationTable.updatedAt])
            ReaderAnnotationTable.update(
                where = {
                    (ReaderAnnotationTable.bookId.eq(bookId)) and
                        (ReaderAnnotationTable.id.eq(annotationId)) and
                        ReaderAnnotationTable.deletedAt.isNull()
                }
            ) {
                it[deletedAt] = deletedTs
                it[updatedAt] = deletedTs
                it[syncVersion] = existing[ReaderAnnotationTable.syncVersion] + 1L
            } > 0
        }
        if (changed) changes.value += 1
    }

    override suspend fun deleteAllForBook(bookId: String) {
        val changed = transaction {
            val now = Clock.System.now().toEpochMilliseconds()
            val activeRows = ReaderAnnotationTable.selectAll()
                .where {
                    ReaderAnnotationTable.bookId.eq(bookId) and ReaderAnnotationTable.deletedAt.isNull()
                }
                .toList()
            if (activeRows.isEmpty()) return@transaction false

            for (row in activeRows) {
                val rowId = row[ReaderAnnotationTable.id]
                val deletedTs = maxOf(now, row[ReaderAnnotationTable.updatedAt])
                ReaderAnnotationTable.update(where = { ReaderAnnotationTable.id.eq(rowId) }) {
                    it[deletedAt] = deletedTs
                    it[updatedAt] = deletedTs
                    it[syncVersion] = row[ReaderAnnotationTable.syncVersion] + 1L
                }
            }
            true
        }
        if (changed) changes.value += 1
    }

    private fun ResultRow.toReaderAnnotation(): ReaderAnnotation {
        return ReaderAnnotation(
            id = this[ReaderAnnotationTable.id],
            bookId = this[ReaderAnnotationTable.bookId],
            chapterHref = this[ReaderAnnotationTable.chapterHref],
            chapterTitle = this[ReaderAnnotationTable.chapterTitle],
            quoteText = this[ReaderAnnotationTable.quoteText],
            noteText = this[ReaderAnnotationTable.noteText],
            color = this[ReaderAnnotationTable.color],
            style = ReaderAnnotationStyle.fromWireValue(this[ReaderAnnotationTable.style]),
            startCharacter = this[ReaderAnnotationTable.startCharacter],
            endCharacter = this[ReaderAnnotationTable.endCharacter],
            locatorJson = this[ReaderAnnotationTable.locatorJson],
            createdAt = this[ReaderAnnotationTable.createdAt],
            updatedAt = this[ReaderAnnotationTable.updatedAt],
            bookTitle = this[ReaderAnnotationTable.bookTitle],
            bookAuthor = this[ReaderAnnotationTable.bookAuthor],
            deletedAt = this[ReaderAnnotationTable.deletedAt],
            syncVersion = this[ReaderAnnotationTable.syncVersion],
        )
    }
}
