package snd.komelia.ui.reader.epub

import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import snd.komelia.reader.ReaderAnnotation
import snd.komga.client.book.R2Device
import snd.komga.client.book.R2Location
import snd.komga.client.book.R2Locator
import snd.komga.client.book.R2Progression
import kotlin.time.Clock
import kotlin.time.Instant

private val lenientLocatorJson = Json { ignoreUnknownKeys = true }

/** An initial locator passed to the reader; selecting it does not write server progress. */
internal fun chapterStartProgression(href: String, previous: R2Progression?, now: Instant = Clock.System.now()): R2Progression {
    val resource = epubResourceName(href)
    val fragment = href.substringAfter('#', "").takeIf { it.isNotEmpty() }
    val locator = R2Locator(href = resource.substringBefore('#'), type = "application/xhtml+xml",
        locations = R2Location(fragment = fragment?.let(::listOf), progression = 0f))
    return if (previous == null) R2Progression(modified = now, device = R2Device("unused", "Komelia"), locator = locator)
        else previous.copy(modified = now, locator = locator)
}

/** Build an initial progression targeting a saved annotation's locator when available, falling back to chapter start. */
internal fun annotationStartProgression(
    annotation: ReaderAnnotation,
    previous: R2Progression?,
    now: Instant = Clock.System.now(),
): R2Progression {
    val parsedLocator = annotation.locatorJson?.let { raw ->
        runCatching { parseSavedLocator(raw, annotation.chapterHref) }.getOrNull()
    }
    if (parsedLocator != null) {
        return if (previous == null) R2Progression(modified = now, device = R2Device("unused", "Komelia"), locator = parsedLocator)
        else previous.copy(modified = now, locator = parsedLocator)
    }
    return chapterStartProgression(annotation.chapterHref, previous, now)
}

private fun parseSavedLocator(raw: String, fallbackChapterHref: String): R2Locator? {
    val obj = lenientLocatorJson.parseToJsonElement(raw) as? JsonObject ?: return null
    val rawHref = (obj["href"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: fallbackChapterHref
    val resource = epubResourceName(rawHref).substringBefore('#').ifBlank { return null }
    val type = (obj["type"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: "application/xhtml+xml"
    val locationsObj = obj["locations"] as? JsonObject
    val fragmentList = when (val fragEl = locationsObj?.get("fragment") ?: locationsObj?.get("fragments")) {
        is JsonPrimitive -> fragEl.content.takeIf { it.isNotBlank() }?.let(::listOf)
        is JsonArray -> fragEl.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(String::isNotBlank) }.takeIf { it.isNotEmpty() }
        else -> fallbackChapterHref.substringAfter('#', "").takeIf { it.isNotEmpty() }?.let(::listOf)
    }
    val progression = (locationsObj?.get("progression") as? JsonPrimitive)?.floatOrNull ?: 0f
    val position = (locationsObj?.get("position") as? JsonPrimitive)?.intOrNull
    val totalProgression = (locationsObj?.get("totalProgression") as? JsonPrimitive)?.floatOrNull
    return R2Locator(
        href = resource,
        type = type,
        locations = R2Location(
            fragment = fragmentList,
            progression = progression,
            position = position,
            totalProgression = totalProgression,
        ),
    )
}

/** Preserve the reader's own character-count rules when locating an anchor inside a chapter. */
internal fun epubPrefixBeforeElement(root: Element, target: Element): Element {
    val prefix = Element("div")
    fun copyBefore(node: Node, destination: Element): Boolean {
        if (node === target) return true
        if (node is Element) {
            val copy = Element(node.tagName())
            node.attributes().forEach { copy.attr(it.key, it.value) }
            destination.appendChild(copy)
            for (child in node.childNodes()) if (copyBefore(child, copy)) return true
        } else destination.appendChild(node.clone())
        return false
    }
    for (child in root.childNodes()) if (copyBefore(child, prefix)) break
    return prefix
}
