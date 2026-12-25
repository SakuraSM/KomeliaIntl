package snd.komelia.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Clock

const val DEFAULT_ANNOTATION_COLOR = "#facc15"
val READER_ANNOTATION_PALETTE = listOf(
    "#facc15",
    "#4ade80",
    "#60a5fa",
    "#f472b6",
    "#c084fc",
)

@Serializable
enum class ReaderAnnotationStyle(val wireValue: String) {
    @SerialName("highlight")
    HIGHLIGHT("highlight"),

    @SerialName("underline")
    UNDERLINE("underline"),

    @SerialName("wavy")
    WAVY("wavy"),
    ;

    companion object {
        fun fromWireValue(raw: String?): ReaderAnnotationStyle {
            if (raw.isNullOrBlank()) return HIGHLIGHT
            return entries.firstOrNull {
                it.wireValue.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: HIGHLIGHT
        }
    }
}

@Serializable
data class ReaderAnnotation(
    val id: String,
    val bookId: String,
    val chapterHref: String,
    val chapterTitle: String = "",
    val quoteText: String,
    val noteText: String = "",
    val color: String = DEFAULT_ANNOTATION_COLOR,
    val style: ReaderAnnotationStyle = ReaderAnnotationStyle.HIGHLIGHT,
    val startCharacter: Long = 0L,
    val endCharacter: Long = 0L,
    val locatorJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val deletedAt: Long? = null,
    val syncVersion: Long = 1L,
)

fun normalizeAnnotationChapterHref(href: String): String {
    val withoutFragment = href.substringBefore('#').trim()
    if (withoutFragment.isBlank()) return ""
    val resourceMarker = "/resource/"
    val resourceIndex = withoutFragment.indexOf(resourceMarker)
    val stripped = if (resourceIndex >= 0) {
        withoutFragment.substring(resourceIndex + resourceMarker.length)
    } else {
        withoutFragment.substringAfter("://", withoutFragment)
            .let { afterScheme ->
                if (withoutFragment.contains("://")) afterScheme.substringAfter('/', afterScheme)
                else afterScheme
            }
    }
    return stripped.trimStart('/')
}

interface ReaderAnnotationRepository {
    fun observeByBook(bookId: String): Flow<List<ReaderAnnotation>>
    suspend fun getByBook(bookId: String): List<ReaderAnnotation>
    fun observeAll(): Flow<List<ReaderAnnotation>>
    suspend fun getAll(): List<ReaderAnnotation>
    suspend fun getAllIncludingDeleted(): List<ReaderAnnotation>
    suspend fun upsert(annotation: ReaderAnnotation)
    suspend fun upsertRaw(annotation: ReaderAnnotation)
    suspend fun delete(bookId: String, annotationId: String)
    suspend fun deleteAllForBook(bookId: String)
}

class InMemoryReaderAnnotationRepository(
    initial: List<ReaderAnnotation> = emptyList(),
) : ReaderAnnotationRepository {
    private val store = MutableStateFlow(initial.associateBy { it.bookId to it.id })

    override fun observeByBook(bookId: String): Flow<List<ReaderAnnotation>> =
        store.map { entries -> sortedForBook(entries.values, bookId) }

    override suspend fun getByBook(bookId: String): List<ReaderAnnotation> =
        sortedForBook(store.value.values, bookId)

    override fun observeAll(): Flow<List<ReaderAnnotation>> =
        store.map { entries -> sortedAll(entries.values) }

    override suspend fun getAll(): List<ReaderAnnotation> =
        sortedAll(store.value.values)

    override suspend fun getAllIncludingDeleted(): List<ReaderAnnotation> =
        store.value.values.sortedWith(
            compareBy<ReaderAnnotation>({ it.bookId }, { it.startCharacter }, { it.createdAt }, { it.id })
        )

    override suspend fun upsert(annotation: ReaderAnnotation) {
        val key = annotation.bookId to annotation.id
        val existing = store.value[key]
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
        store.value = store.value + (key to normalized)
    }

    override suspend fun upsertRaw(annotation: ReaderAnnotation) {
        val normalized = annotation.copy(
            chapterHref = normalizeAnnotationChapterHref(annotation.chapterHref),
            color = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
            syncVersion = annotation.syncVersion.coerceAtLeast(1L),
        )
        store.value = store.value + ((normalized.bookId to normalized.id) to normalized)
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        val key = bookId to annotationId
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

    private fun sortedForBook(values: Collection<ReaderAnnotation>, bookId: String): List<ReaderAnnotation> {
        return values
            .filter { it.bookId == bookId && it.deletedAt == null }
            .sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))
    }

    private fun sortedAll(values: Collection<ReaderAnnotation>): List<ReaderAnnotation> {
        return values
            .filter { it.deletedAt == null }
            .sortedWith(
                compareByDescending<ReaderAnnotation> { it.updatedAt }
                    .thenByDescending { it.createdAt }
                    .thenBy { it.id }
            )
    }
}
