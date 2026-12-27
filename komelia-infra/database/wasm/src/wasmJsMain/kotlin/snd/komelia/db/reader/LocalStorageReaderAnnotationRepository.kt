package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.normalizeAnnotationChapterHref
import kotlin.time.Clock

internal const val readerAnnotationsKey = "readerAnnotations"

class LocalStorageReaderAnnotationRepository : ReaderAnnotationRepository {
    private val changes = MutableStateFlow(0L)
    private val mapSerializer = MapSerializer(String.serializer(), ListSerializer(ReaderAnnotation.serializer()))

    init {
        registerCrossTabStorageListener(changes)
    }

    override fun observeByBook(bookId: String): Flow<List<ReaderAnnotation>> =
        changes.map { getByBook(bookId) }

    override suspend fun getByBook(bookId: String): List<ReaderAnnotation> =
        readMap()[bookId].orEmpty()
            .filter { it.deletedAt == null }
            .sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))

    override fun observeAll(): Flow<List<ReaderAnnotation>> =
        changes.map { getAll() }

    override suspend fun getAll(): List<ReaderAnnotation> =
        readMap().values.flatten()
            .filter { it.deletedAt == null }
            .sortedWith(
                compareByDescending<ReaderAnnotation> { it.updatedAt }
                    .thenByDescending { it.createdAt }
                    .thenBy { it.id }
            )

    override suspend fun getAllIncludingDeleted(): List<ReaderAnnotation> =
        readMap().values.flatten()
            .sortedWith(compareBy<ReaderAnnotation>({ it.bookId }, { it.startCharacter }, { it.createdAt }, { it.id }))

    override suspend fun upsert(annotation: ReaderAnnotation) {
        val current = readMap().toMutableMap()
        val existingList = current[annotation.bookId].orEmpty()
        val existing = existingList.firstOrNull { it.id == annotation.id }
        val nextVersion = if (existing == null) {
            annotation.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, annotation.syncVersion) + 1L
        }
        val normalized = annotation.copy(
            chapterHref = normalizeAnnotationChapterHref(annotation.chapterHref),
            color = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
            bookTitle = annotation.bookTitle.ifBlank { existing?.bookTitle.orEmpty() },
            bookAuthor = annotation.bookAuthor.ifBlank { existing?.bookAuthor.orEmpty() },
            createdAt = existing?.createdAt ?: annotation.createdAt,
            deletedAt = null,
            syncVersion = nextVersion,
        )
        current[normalized.bookId] = existingList.filterNot { it.id == normalized.id } + normalized
        writeStorageMap(readerAnnotationsKey, current, mapSerializer)
        changes.value += 1
    }

    override suspend fun upsertRaw(annotation: ReaderAnnotation) {
        val current = readMap().toMutableMap()
        val normalized = annotation.copy(
            chapterHref = normalizeAnnotationChapterHref(annotation.chapterHref),
            color = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
            syncVersion = annotation.syncVersion.coerceAtLeast(1L),
        )
        val updatedList = current[normalized.bookId].orEmpty().filterNot { it.id == normalized.id } + normalized
        current[normalized.bookId] = updatedList
        writeStorageMap(readerAnnotationsKey, current, mapSerializer)
        changes.value += 1
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        val current = readMap().toMutableMap()
        val existingList = current[bookId].orEmpty()
        val existing = existingList.firstOrNull { it.id == annotationId } ?: return
        if (existing.deletedAt != null) return
        val now = Clock.System.now().toEpochMilliseconds()
        val deletedTs = maxOf(now, existing.updatedAt)
        val tombstoned = existing.copy(
            deletedAt = deletedTs,
            updatedAt = deletedTs,
            syncVersion = existing.syncVersion + 1L,
        )
        current[bookId] = existingList.filterNot { it.id == annotationId } + tombstoned
        writeStorageMap(readerAnnotationsKey, current, mapSerializer)
        changes.value += 1
    }

    override suspend fun deleteAllForBook(bookId: String) {
        val current = readMap().toMutableMap()
        val existingList = current[bookId].orEmpty()
        if (existingList.none { it.deletedAt == null }) return
        val now = Clock.System.now().toEpochMilliseconds()
        current[bookId] = existingList.map { existing ->
            if (existing.deletedAt == null) {
                val deletedTs = maxOf(now, existing.updatedAt)
                existing.copy(
                    deletedAt = deletedTs,
                    updatedAt = deletedTs,
                    syncVersion = existing.syncVersion + 1L,
                )
            } else {
                existing
            }
        }
        writeStorageMap(readerAnnotationsKey, current, mapSerializer)
        changes.value += 1
    }

    private fun readMap(): Map<String, List<ReaderAnnotation>> =
        readStorageMapWithRecovery(readerAnnotationsKey)
}
