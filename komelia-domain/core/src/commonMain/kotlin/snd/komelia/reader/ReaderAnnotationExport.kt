package snd.komelia.reader

import snd.komelia.settings.model.TtsuAnnotation

fun formatAnnotationsAsMarkdown(
    bookTitle: String,
    annotations: List<ReaderAnnotation>,
    author: String? = null,
): String {
    val cleanTitle = bookTitle.trim().ifBlank { "Untitled" }
    val ordered = annotations
        .filter { it.deletedAt == null }
        .sortedWith(compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id }))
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

fun formatMultiBookAnnotationsAsMarkdown(
    annotations: List<ReaderAnnotation>,
    bookTitles: Map<String, String> = emptyMap(),
    bookAuthors: Map<String, String> = emptyMap(),
    obsidianFrontmatter: Boolean = false,
    exportedDate: String? = null,
): String {
    val active = annotations.filter { it.deletedAt == null }
    val groupedByBook = active.groupBy { it.bookId }
    val orderedBooks = groupedByBook.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, List<ReaderAnnotation>>> { entry ->
                entry.value.maxOfOrNull { it.updatedAt } ?: 0L
            }.thenBy { it.key }
        )

    return buildString {
        if (obsidianFrontmatter) {
            append("---\n")
            append("title: \"Komelia Reading Notes\"\n")
            if (!exportedDate.isNullOrBlank()) {
                append("exported: \"").append(escapeYamlString(exportedDate)).append("\"\n")
            }
            append("books: ").append(orderedBooks.size).append('\n')
            append("count: ").append(active.size).append('\n')
            append("tags:\n")
            append("  - komelia\n")
            append("  - reading-notes\n")
            append("---\n\n")
        }

        append("# Komelia Reading Notes\n")
        if (orderedBooks.isEmpty()) return@buildString

        for ((index, entry) in orderedBooks.withIndex()) {
            val bookId = entry.key
            val items = entry.value.sortedWith(
                compareBy<ReaderAnnotation>({ it.startCharacter }, { it.createdAt }, { it.id })
            )
            val resolvedTitle = bookTitles[bookId]?.trim()?.takeIf { it.isNotEmpty() }
                ?: items.firstNotNullOfOrNull { it.bookTitle.trim().takeIf(String::isNotEmpty) }
                ?: bookId
            val resolvedAuthor = bookAuthors[bookId]?.trim()?.takeIf { it.isNotEmpty() }
                ?: items.firstNotNullOfOrNull { it.bookAuthor.trim().takeIf(String::isNotEmpty) }

            if (index > 0) append('\n')
            append('\n').append("## ").append(resolvedTitle).append('\n')
            if (!resolvedAuthor.isNullOrBlank()) {
                append('\n').append("Author: ").append(resolvedAuthor).append('\n')
            }

            val byChapter = linkedMapOf<String, MutableList<ReaderAnnotation>>()
            for (item in items) {
                val heading = item.chapterTitle.trim().ifBlank {
                    item.chapterHref.ifBlank { "Content" }
                }
                byChapter.getOrPut(heading) { mutableListOf() }.add(item)
            }

            for ((chapterHeading, chapterItems) in byChapter) {
                append('\n').append("### ").append(chapterHeading).append('\n')
                for (annotation in chapterItems) {
                    append('\n')
                    for (line in annotation.quoteText.trim().lines()) {
                        append("> ").append(line).append('\n')
                    }
                    if (annotation.noteText.isNotBlank()) {
                        append('\n').append("- Note: ").append(annotation.noteText.trim()).append('\n')
                    }
                }
            }
        }
    }
}

private fun escapeYamlString(value: String): String {
    return buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n', '\r' -> append(' ')
                else -> append(ch)
            }
        }
    }
}
