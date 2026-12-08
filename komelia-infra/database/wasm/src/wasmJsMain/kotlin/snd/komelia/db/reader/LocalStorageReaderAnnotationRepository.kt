package snd.komelia.db.reader

import kotlinx.browser.localStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.w3c.dom.set
import snd.komelia.db.LocalStorageJson
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.normalizeAnnotationChapterHref

private const val readerAnnotationsKey = "readerAnnotations"

class LocalStorageReaderAnnotationRepository : ReaderAnnotationRepository {
    private val json = LocalStorageJson.json
    private val changes = MutableStateFlow(0L)

    override fun observeByBook(bookId: String): Flow<List<ReaderAnnotation>> =
        changes.map { getByBook(bookId) }

    override suspend fun getByBook(bookId: String): List<ReaderAnnotation> =
        readMap()[bookId].orEmpty()
            .sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))

    override suspend fun getAll(): List<ReaderAnnotation> =
        readMap().values.flatten()
            .sortedWith(compareBy<ReaderAnnotation>({ it.bookId }, { it.startCharacter }, { it.createdAt }))

    override suspend fun upsert(annotation: ReaderAnnotation) {
        val current = readMap().toMutableMap()
        val normalized = annotation.copy(
            chapterHref = normalizeAnnotationChapterHref(annotation.chapterHref),
            color = annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
        )
        val updatedList = current[normalized.bookId].orEmpty()
            .filterNot { it.id == normalized.id } + normalized
        current[normalized.bookId] = updatedList
        writeMap(current)
        changes.value += 1
    }

    override suspend fun delete(bookId: String, annotationId: String) {
        val current = readMap().toMutableMap()
        val filtered = current[bookId].orEmpty().filterNot { it.id == annotationId }
        if (filtered.isEmpty()) current.remove(bookId) else current[bookId] = filtered
        writeMap(current)
        changes.value += 1
    }

    override suspend fun deleteAllForBook(bookId: String) {
        val current = readMap().toMutableMap()
        current.remove(bookId)
        writeMap(current)
        changes.value += 1
    }

    private fun readMap(): Map<String, List<ReaderAnnotation>> {
        val raw = localStorage.getItem(readerAnnotationsKey) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, List<ReaderAnnotation>>>(raw) }
            .getOrDefault(emptyMap())
    }

    private fun writeMap(map: Map<String, List<ReaderAnnotation>>) {
        localStorage[readerAnnotationsKey] = json.encodeToString(map)
    }
}
