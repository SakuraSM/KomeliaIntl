package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.upsert
import snd.komelia.db.ExposedRepository
import snd.komelia.db.tables.ReaderAnnotationTable
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.normalizeAnnotationChapterHref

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
                .where { ReaderAnnotationTable.bookId.eq(bookId) }
                .orderBy(
                    ReaderAnnotationTable.startCharacter to SortOrder.ASC,
                    ReaderAnnotationTable.createdAt to SortOrder.ASC,
                    ReaderAnnotationTable.id to SortOrder.ASC,
                )
                .map { it.toReaderAnnotation() }
        }
    }

    override suspend fun getAll(): List<ReaderAnnotation> {
        return transaction {
            ReaderAnnotationTable.selectAll()
                .orderBy(
                    ReaderAnnotationTable.bookId to SortOrder.ASC,
                    ReaderAnnotationTable.startCharacter to SortOrder.ASC,
                    ReaderAnnotationTable.createdAt to SortOrder.ASC,
                )
                .map { it.toReaderAnnotation() }
        }
    }

    override suspend fun upsert(annotation: ReaderAnnotation) {
        transaction {
            val normalizedHref = normalizeAnnotationChapterHref(annotation.chapterHref)
            val colorValue = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR }
            ReaderAnnotationTable.upsert {
                it[id] = annotation.id
                it[bookId] = annotation.bookId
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
            }
        }
        changes.value += 1
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        transaction {
            ReaderAnnotationTable.deleteWhere {
                (ReaderAnnotationTable.bookId.eq(bookId)) and (ReaderAnnotationTable.id.eq(annotationId))
            }
        }
        changes.value += 1
    }

    override suspend fun deleteAllForBook(bookId: String) {
        transaction {
            ReaderAnnotationTable.deleteWhere { ReaderAnnotationTable.bookId.eq(bookId) }
        }
        changes.value += 1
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
        )
    }
}
