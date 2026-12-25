package snd.komelia.ui.study

import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle

data class NotesHubFilterState(
    val query: String = "",
    val bookId: String? = null,
    val color: String? = null,
    val style: ReaderAnnotationStyle? = null,
    val notesOnly: Boolean = false,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || bookId != null || color != null || style != null || notesOnly
}

data class NotesHubBookOption(
    val bookId: String,
    val title: String,
    val count: Int,
)

fun filterNotesHubAnnotations(
    annotations: List<ReaderAnnotation>,
    filter: NotesHubFilterState,
    resolvedTitles: Map<String, String> = emptyMap(),
): List<ReaderAnnotation> {
    val normalizedQuery = filter.query.trim().lowercase()
    return annotations.filter { item ->
        if (item.deletedAt != null) return@filter false
        if (filter.bookId != null && item.bookId != filter.bookId) return@filter false
        if (filter.color != null && !item.color.equals(filter.color, ignoreCase = true)) return@filter false
        if (filter.style != null && item.style != filter.style) return@filter false
        if (filter.notesOnly && item.noteText.isBlank()) return@filter false
        if (normalizedQuery.isNotEmpty()) {
            val resolvedTitle = resolvedTitles[item.bookId].orEmpty()
            val matches = item.quoteText.lowercase().contains(normalizedQuery) ||
                item.noteText.lowercase().contains(normalizedQuery) ||
                item.chapterTitle.lowercase().contains(normalizedQuery) ||
                item.bookTitle.lowercase().contains(normalizedQuery) ||
                resolvedTitle.lowercase().contains(normalizedQuery)
            if (!matches) return@filter false
        }
        true
    }
}

fun extractNotesHubBooks(
    annotations: List<ReaderAnnotation>,
    resolvedTitles: Map<String, String> = emptyMap(),
): List<NotesHubBookOption> {
    val active = annotations.filter { it.deletedAt == null }
    return active.groupBy { it.bookId }
        .entries
        .map { (bookId, items) ->
            val title = resolvedTitles[bookId]?.trim()?.takeIf { it.isNotEmpty() }
                ?: items.firstNotNullOfOrNull { it.bookTitle.trim().takeIf(String::isNotEmpty) }
                ?: bookId
            NotesHubBookOption(
                bookId = bookId,
                title = title,
                count = items.size,
            )
        }
        .sortedWith(
            compareByDescending<NotesHubBookOption> { it.count }
                .thenBy { it.title.lowercase() }
                .thenBy { it.bookId }
        )
}
