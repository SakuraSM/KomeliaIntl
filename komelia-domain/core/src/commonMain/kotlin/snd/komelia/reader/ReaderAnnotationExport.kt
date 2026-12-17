package snd.komelia.reader

import snd.komelia.settings.model.TtsuAnnotation

fun formatAnnotationsAsMarkdown(
    bookTitle: String,
    annotations: List<ReaderAnnotation>,
    author: String? = null,
): String {
    val cleanTitle = bookTitle.trim().ifBlank { "Untitled" }
    val ordered = annotations.sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))
    return buildString {
        append("# ").append(cleanTitle).append('\n')
        if (!author.isNullOrBlank()) {
            append('\n').append(author.trim()).append('\n')
        }
        append('\n').append("共 ${ordered.size} 条划线/笔记").append('\n')

        if (ordered.isEmpty()) return@buildString

        val grouped = linkedMapOf<String, MutableList<ReaderAnnotation>>()
        for (item in ordered) {
            val heading = item.chapterTitle.trim().ifBlank {
                item.chapterHref.ifBlank { "正文" }
            }
            grouped.getOrPut(heading) { mutableListOf() }.add(item)
        }

        for ((chapterHeading, items) in grouped) {
            append('\n').append("## ").append(chapterHeading).append('\n')
            for (annotation in items) {
                val quoteLines = annotation.quoteText.trim().lines()
                append('\n')
                for (line in quoteLines) {
                    append("> ").append(line).append('\n')
                }
                if (annotation.noteText.isNotBlank()) {
                    append('\n').append("- 笔记：").append(annotation.noteText.trim()).append('\n')
                }
            }
        }
    }
}

fun convertLegacyTtsuAnnotations(
    bookId: String,
    legacy: List<TtsuAnnotation>,
    existingIds: Set<String>,
): List<ReaderAnnotation> {
    return legacy.mapNotNull { old ->
        if (old.id in existingIds) return@mapNotNull null
        val targetBookId = old.bookId.ifBlank { bookId }
        if (targetBookId != bookId) return@mapNotNull null
        ReaderAnnotation(
            id = old.id,
            bookId = bookId,
            chapterHref = normalizeAnnotationChapterHref(old.chapterReference),
            chapterTitle = "",
            quoteText = old.text,
            noteText = "",
            color = old.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
            style = ReaderAnnotationStyle.HIGHLIGHT,
            startCharacter = old.startCharacter,
            endCharacter = old.endCharacter,
            locatorJson = null,
            createdAt = old.createdAt,
            updatedAt = old.updatedAt,
        )
    }
}
