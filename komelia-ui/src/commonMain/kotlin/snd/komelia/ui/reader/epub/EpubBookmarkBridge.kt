package snd.komelia.ui.reader.epub

import kotlinx.serialization.Serializable
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.ReaderBookmark
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.matchesBookmarkLocation
import snd.komelia.reader.normalizeAnnotationChapterHref
import snd.webview.KomeliaWebview
import kotlin.time.Clock
import kotlin.uuid.Uuid

@Serializable
data class EpubBookmarkToggleRequest(
    val chapterHref: String,
    val chapterTitle: String = "",
    val label: String = "",
    val excerpt: String = "",
    val progression: Double? = null,
    val characterOffset: Long = 0L,
    val locatorJson: String? = null,
    val engine: String = "",
)

@Serializable
data class EpubBookmarkDeleteRequest(
    val id: String,
)

@Serializable
data class EpubBookmarkToggleResponse(
    val action: String,
    val bookmark: ReaderBookmark? = null,
    val bookmarks: List<ReaderBookmark>,
)

internal class EpubBookmarkController(
    private val bookIdProvider: () -> String,
    private val bookTitleProvider: () -> String,
    bookmarkRepository: ReaderBookmarkRepository,
    private val incognito: Boolean = false,
) {
    private val effectiveRepository: ReaderBookmarkRepository =
        if (incognito) InMemoryReaderBookmarkRepository() else bookmarkRepository

    suspend fun getBookBookmarks(): List<ReaderBookmark> {
        val currentBookId = bookIdProvider()
        if (currentBookId.isBlank()) return emptyList()
        return effectiveRepository.getByBook(currentBookId)
    }

    suspend fun toggleBookBookmark(request: EpubBookmarkToggleRequest): EpubBookmarkToggleResponse {
        val currentBookId = bookIdProvider()
        if (currentBookId.isBlank()) {
            return EpubBookmarkToggleResponse(action = "noop", bookmark = null, bookmarks = emptyList())
        }

        val normalizedHref = normalizeAnnotationChapterHref(request.chapterHref)
        if (normalizedHref.isBlank()) {
            return EpubBookmarkToggleResponse("noop", bookmarks = effectiveRepository.getByBook(currentBookId))
        }
        val clampedProgression = request.progression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        val sanitizedOffset = request.characterOffset.coerceAtLeast(0L)
        val currentBookmarks = effectiveRepository.getByBook(currentBookId)
        val existingMatch = currentBookmarks.firstOrNull { existing ->
            matchesBookmarkLocation(
                existing = existing,
                chapterHref = normalizedHref,
                progression = clampedProgression,
                characterOffset = sanitizedOffset,
            )
        }
        if (existingMatch != null) {
            effectiveRepository.delete(currentBookId, existingMatch.id)
            return EpubBookmarkToggleResponse(
                action = "removed",
                bookmark = existingMatch,
                bookmarks = effectiveRepository.getByBook(currentBookId),
            )
        }

        val now = Clock.System.now().toEpochMilliseconds()
        val created = ReaderBookmark(
            id = Uuid.random().toString(),
            bookId = currentBookId,
            bookTitle = bookTitleProvider(),
            chapterHref = normalizedHref,
            chapterTitle = request.chapterTitle.trim().take(160),
            label = request.label.trim().take(160),
            excerpt = request.excerpt.trim().take(280),
            progression = clampedProgression,
            characterOffset = sanitizedOffset,
            locatorJson = request.locatorJson,
            engine = request.engine.trim().take(32),
            createdAt = now,
            updatedAt = now,
        )
        effectiveRepository.upsert(created)
        return EpubBookmarkToggleResponse(
            action = "added",
            bookmark = created,
            bookmarks = effectiveRepository.getByBook(currentBookId),
        )
    }

    suspend fun deleteBookBookmark(request: EpubBookmarkDeleteRequest): List<ReaderBookmark> {
        val currentBookId = bookIdProvider()
        if (currentBookId.isBlank()) return emptyList()
        if (request.id.isNotBlank()) {
            effectiveRepository.delete(currentBookId, request.id)
        }
        return effectiveRepository.getByBook(currentBookId)
    }
}

suspend fun bindEpubBookmarkBridge(
    webview: KomeliaWebview,
    bookIdProvider: () -> String,
    bookTitleProvider: () -> String,
    bookmarkRepository: ReaderBookmarkRepository,
    incognito: Boolean = false,
) {
    val controller = EpubBookmarkController(
        bookIdProvider = bookIdProvider,
        bookTitleProvider = bookTitleProvider,
        bookmarkRepository = bookmarkRepository,
        incognito = incognito,
    )
    webview.bind<Unit, List<ReaderBookmark>>("getBookBookmarks") {
        controller.getBookBookmarks()
    }
    webview.bind<EpubBookmarkToggleRequest, EpubBookmarkToggleResponse>("toggleBookBookmark") { request ->
        controller.toggleBookBookmark(request)
    }
    webview.bind<EpubBookmarkDeleteRequest, List<ReaderBookmark>>("deleteBookBookmark") { request ->
        controller.deleteBookBookmark(request)
    }
}
