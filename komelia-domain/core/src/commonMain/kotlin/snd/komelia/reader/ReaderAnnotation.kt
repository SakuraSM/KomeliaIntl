package snd.komelia.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    suspend fun getAll(): List<ReaderAnnotation>
    suspend fun upsert(annotation: ReaderAnnotation)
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

    override suspend fun getAll(): List<ReaderAnnotation> =
        store.value.values.sortedWith(compareBy<ReaderAnnotation>({ it.bookId }, { it.startCharacter }, { it.createdAt }))

    override suspend fun upsert(annotation: ReaderAnnotation) {
        val normalized = annotation.copy(
            chapterHref = normalizeAnnotationChapterHref(annotation.chapterHref),
            color = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
        )
        store.value = store.value + ((normalized.bookId to normalized.id) to normalized)
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        store.value = store.value - (bookId to annotationId)
    }

    override suspend fun deleteAllForBook(bookId: String) {
        store.value = store.value.filterKeys { it.first != bookId }
    }

    private fun sortedForBook(values: Collection<ReaderAnnotation>, bookId: String): List<ReaderAnnotation> {
        return values
            .filter { it.bookId == bookId }
            .sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))
    }
}
