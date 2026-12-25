package snd.komelia.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.time.Clock

@Serializable
data class ReaderBookmark(
    val id: String,
    val bookId: String,
    val bookTitle: String = "",
    val chapterHref: String,
    val chapterTitle: String = "",
    val label: String = "",
    val excerpt: String = "",
    val progression: Double? = null,
    val characterOffset: Long = 0L,
    val locatorJson: String? = null,
    val engine: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncVersion: Long = 1L,
)

fun matchesBookmarkLocation(
    existing: ReaderBookmark,
    chapterHref: String,
    progression: Double?,
    characterOffset: Long,
): Boolean {
    if (existing.deletedAt != null) return false
    val existingHref = normalizeAnnotationChapterHref(existing.chapterHref)
    val targetHref = normalizeAnnotationChapterHref(chapterHref)
    if (existingHref != targetHref) return false

    val existingProg = existing.progression
    if (existingProg != null && progression != null) {
        return abs(existingProg - progression) <= 0.015
    }
    if (existing.characterOffset > 0L || characterOffset > 0L) {
        return abs(existing.characterOffset - characterOffset) <= 80L
    }
    return true
}

interface ReaderBookmarkRepository {
    fun observeByBook(bookId: String): Flow<List<ReaderBookmark>>
    suspend fun getByBook(bookId: String): List<ReaderBookmark>
    fun observeAll(): Flow<List<ReaderBookmark>>
    suspend fun getAll(): List<ReaderBookmark>
    suspend fun getAllIncludingDeleted(): List<ReaderBookmark>
    suspend fun upsert(bookmark: ReaderBookmark)
    suspend fun upsertRaw(bookmark: ReaderBookmark)
    suspend fun delete(bookId: String, bookmarkId: String)
    suspend fun deleteAllForBook(bookId: String)
}

class InMemoryReaderBookmarkRepository(
    initial: List<ReaderBookmark> = emptyList(),
) : ReaderBookmarkRepository {
    private val store = MutableStateFlow(initial.associateBy { it.bookId to it.id })

    override fun observeByBook(bookId: String): Flow<List<ReaderBookmark>> =
        store.map { entries -> sortedForBook(entries.values, bookId) }

    override suspend fun getByBook(bookId: String): List<ReaderBookmark> =
        sortedForBook(store.value.values, bookId)

    override fun observeAll(): Flow<List<ReaderBookmark>> =
        store.map { entries -> sortedAll(entries.values) }

    override suspend fun getAll(): List<ReaderBookmark> =
        sortedAll(store.value.values)

    override suspend fun getAllIncludingDeleted(): List<ReaderBookmark> =
        store.value.values.sortedWith(
            compareBy<ReaderBookmark>({ it.bookId }, { it.createdAt }, { it.id })
        )

    override suspend fun upsert(bookmark: ReaderBookmark) {
        val key = bookmark.bookId to bookmark.id
        val existing = store.value[key]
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
        store.value = store.value + (key to normalized)
    }

    override suspend fun upsertRaw(bookmark: ReaderBookmark) {
        val normalized = bookmark.copy(
            chapterHref = normalizeAnnotationChapterHref(bookmark.chapterHref),
            syncVersion = bookmark.syncVersion.coerceAtLeast(1L),
        )
        store.value = store.value + ((normalized.bookId to normalized.id) to normalized)
    }

    override suspend fun delete(bookId: String, bookmarkId: String) {
        val key = bookId to bookmarkId
        val existing = store.value[key] ?: return
        if (existing.deletedAt != null) return
        val now = Clock.System.now().toEpochMilliseconds()
        val deletedTimestamp = maxOf(now, existing.updatedAt)
        val tombstoned = existing.copy(
            deletedAt = deletedTimestamp,
            updatedAt = deletedTimestamp,
            syncVersion = existing.syncVersion + 1L,
        )
        store.value = store.value + (key to tombstoned)
    }

    override suspend fun deleteAllForBook(bookId: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        val updated = store.value.toMutableMap()
        var changed = false
        for ((key, existing) in store.value) {
            if (key.first == bookId && existing.deletedAt == null) {
                val deletedTimestamp = maxOf(now, existing.updatedAt)
                updated[key] = existing.copy(
                    deletedAt = deletedTimestamp,
                    updatedAt = deletedTimestamp,
                    syncVersion = existing.syncVersion + 1L,
                )
                changed = true
            }
        }
        if (changed) {
            store.value = updated
        }
    }

    private fun sortedForBook(values: Collection<ReaderBookmark>, bookId: String): List<ReaderBookmark> {
        return values
            .filter { it.bookId == bookId && it.deletedAt == null }
            .sortedWith(compareByDescending<ReaderBookmark> { it.createdAt }.thenBy { it.id })
    }

    private fun sortedAll(values: Collection<ReaderBookmark>): List<ReaderBookmark> {
        return values
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReaderBookmark> { it.createdAt }.thenBy { it.id })
    }
}
