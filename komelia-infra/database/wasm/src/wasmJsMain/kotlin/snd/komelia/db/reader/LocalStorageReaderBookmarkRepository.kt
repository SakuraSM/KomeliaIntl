package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import snd.komelia.reader.ReaderBookmark
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.normalizeAnnotationChapterHref
import kotlin.time.Clock

internal const val readerBookmarksKey = "readerBookmarks"

class LocalStorageReaderBookmarkRepository : ReaderBookmarkRepository {
    private val changes = MutableStateFlow(0L)
    private val mapSerializer = MapSerializer(String.serializer(), ListSerializer(ReaderBookmark.serializer()))

    init {
        registerCrossTabStorageListener(changes)
    }

    override fun observeByBook(bookId: String): Flow<List<ReaderBookmark>> =
        changes.map { getByBook(bookId) }

    override suspend fun getByBook(bookId: String): List<ReaderBookmark> =
        readMap()[bookId].orEmpty()
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReaderBookmark> { it.createdAt }.thenBy { it.id })

    override fun observeAll(): Flow<List<ReaderBookmark>> =
        changes.map { getAll() }

    override suspend fun getAll(): List<ReaderBookmark> =
        readMap().values.flatten()
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReaderBookmark> { it.createdAt }.thenBy { it.id })

    override suspend fun getAllIncludingDeleted(): List<ReaderBookmark> =
        readMap().values.flatten()
            .sortedWith(compareBy<ReaderBookmark>({ it.bookId }, { it.createdAt }, { it.id }))

    override suspend fun upsert(bookmark: ReaderBookmark) {
        val current = readMap().toMutableMap()
        val existingList = current[bookmark.bookId].orEmpty()
        val existing = existingList.firstOrNull { it.id == bookmark.id }
        val nextVersion = if (existing == null) {
            bookmark.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, bookmark.syncVersion) + 1L
        }
        val normalized = bookmark.copy(
            chapterHref = normalizeAnnotationChapterHref(bookmark.chapterHref),
            bookTitle = bookmark.bookTitle.ifBlank { existing?.bookTitle.orEmpty() },
            createdAt = existing?.createdAt ?: bookmark.createdAt,
            deletedAt = null,
            syncVersion = nextVersion,
        )
        current[normalized.bookId] = existingList.filterNot { it.id == normalized.id } + normalized
        writeStorageMap(readerBookmarksKey, current, mapSerializer)
        changes.value += 1
    }

    override suspend fun upsertRaw(bookmark: ReaderBookmark) {
        val current = readMap().toMutableMap()
        val normalized = bookmark.copy(
            chapterHref = normalizeAnnotationChapterHref(bookmark.chapterHref),
            syncVersion = bookmark.syncVersion.coerceAtLeast(1L),
        )
        current[normalized.bookId] = current[normalized.bookId].orEmpty().filterNot { it.id == normalized.id } + normalized
        writeStorageMap(readerBookmarksKey, current, mapSerializer)
        changes.value += 1
    }

    override suspend fun delete(bookId: String, bookmarkId: String) {
        val current = readMap().toMutableMap()
        val existingList = current[bookId].orEmpty()
        val existing = existingList.firstOrNull { it.id == bookmarkId } ?: return
        if (existing.deletedAt != null) return
        val now = Clock.System.now().toEpochMilliseconds()
        val deletedTs = maxOf(now, existing.updatedAt)
        val tombstoned = existing.copy(
            deletedAt = deletedTs,
            updatedAt = deletedTs,
            syncVersion = existing.syncVersion + 1L,
        )
        current[bookId] = existingList.filterNot { it.id == bookmarkId } + tombstoned
        writeStorageMap(readerBookmarksKey, current, mapSerializer)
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
        writeStorageMap(readerBookmarksKey, current, mapSerializer)
        changes.value += 1
    }

    private fun readMap(): Map<String, List<ReaderBookmark>> =
        readStorageMapWithRecovery(readerBookmarksKey)
}
