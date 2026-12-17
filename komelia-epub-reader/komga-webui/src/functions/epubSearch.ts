import {convertChineseText} from '../../../shared/chinese-convert.mjs'
import {normalizeChapterHref} from '../../../shared/annotation-utils.mjs'

export interface KomgaSearchChapterSource {
  href: string
  title: string
  plainText: string
}

export interface KomgaBookSearchResult {
  id: string
  chapterHref: string
  normalizedHref: string
  chapterTitle: string
  snippetBefore: string
  snippetMatch: string
  snippetAfter: string
  matchText: string
}

const MAX_RESULTS = 200
const SNIPPET_RADIUS = 32

export function extractPlainTextFromXhtml(markup: string): string {
  if (!markup) return ''
  if (typeof DOMParser !== 'undefined') {
    const doc = new DOMParser().parseFromString(markup, 'text/html')
    doc.querySelectorAll('script, style').forEach(node => node.remove())
    return (doc.body?.textContent ?? '').replace(/\s+/g, ' ').trim()
  }
  return markup
    .replace(/<script[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style[\s\S]*?<\/style>/gi, ' ')
    .replace(/<[^>]+>/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

export function searchChapterSources(
  chapters: KomgaSearchChapterSource[],
  rawQuery: string,
): KomgaBookSearchResult[] {
  const trimmed = rawQuery.trim()
  if (!trimmed) return []

  const needle = convertChineseText(trimmed, 'to_simplified').toLowerCase()
  if (!needle) return []

  const results: KomgaBookSearchResult[] = []
  for (const chapter of chapters) {
    const text = chapter.plainText
    if (!text) continue
    const simplified = convertChineseText(text, 'to_simplified').toLowerCase()
    if (simplified.length !== text.length) continue

    let fromIndex = 0
    while (fromIndex < simplified.length && results.length < MAX_RESULTS) {
      const idx = simplified.indexOf(needle, fromIndex)
      if (idx < 0) break
      const end = idx + needle.length
      const startSnippet = Math.max(0, idx - SNIPPET_RADIUS)
      const endSnippet = Math.min(text.length, end + SNIPPET_RADIUS)
      const normalizedHref = normalizeChapterHref(chapter.href)
      results.push({
        id: `${normalizedHref}:${idx}:${end}`,
        chapterHref: chapter.href,
        normalizedHref,
        chapterTitle: chapter.title || normalizedHref,
        snippetBefore: text.slice(startSnippet, idx),
        snippetMatch: text.slice(idx, end),
        snippetAfter: text.slice(end, endSnippet),
        matchText: text.slice(idx, end),
      })
      fromIndex = Math.max(end, idx + 1)
    }
    if (results.length >= MAX_RESULTS) break
  }
  return results
}
