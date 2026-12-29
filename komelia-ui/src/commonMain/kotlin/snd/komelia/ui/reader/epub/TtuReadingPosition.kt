package snd.komelia.ui.reader.epub

import snd.komelia.codepointsCount
import kotlin.math.abs

private const val CONTEXT_LENGTH = 64

// Count Unicode code points in the same whitespace-free coordinates as TTU.
// A null entry represents a gaiji image, which occupies one reading position.
internal fun ttuBeforeText(nodes: Sequence<String?>, target: Long): String? {
    var remaining = target
    for (text in nodes) {
        if (remaining <= 0) return null
        if (text == null) {
            remaining--
            continue
        }
        val length = codepointsCount(text)
        if (remaining <= length) {
            var end = 0
            while (remaining > 0) {
                end += if (text[end].isHighSurrogate() && text.getOrNull(end + 1)?.isLowSurrogate() == true) 2 else 1
                remaining--
            }
            var start = (end - CONTEXT_LENGTH).coerceAtLeast(0)
            if (text[start].isLowSurrogate()) start++
            return text.substring(start, end)
        }
        remaining -= length
    }
    return null
}

internal fun ttuRestoreOffset(nodes: Sequence<String?>, before: String?, estimate: Long): Long {
    if (before.isNullOrBlank()) return estimate
    var start = 0L
    var nearest: Long? = null
    for (text in nodes) {
        if (text == null) {
            start++
            continue
        }
        var at = text.indexOf(before)
        var counted = 0
        var offset = start
        while (at >= 0) {
            val end = at + before.length
            offset += codepointsCount(text.substring(counted, end))
            counted = end
            if (offset == estimate) return offset
            if (nearest == null || abs(offset - estimate) < abs(nearest - estimate)) {
                nearest = offset
            }
            if (offset > estimate) return nearest
            at = text.indexOf(before, at + 1)
        }
        start = offset + codepointsCount(text.substring(counted))
    }
    return nearest ?: estimate
}
