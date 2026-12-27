import {ANNOTATION_MARK_CSS, chapterTextOffset, nearestQuoteIndex, normalizeChapterHref, wrapRangeTextNodes} from '../../../shared/annotation-utils.mjs'
import {applyChineseConversionToRoot, convertChineseText} from '../../../shared/chinese-convert.mjs'
import {buildTypographyCss, type EpubTypographyState} from '../../../shared/typography.mjs'
import type {KomgaReaderAnnotationDto} from '@/external'

export interface IframeSelectionInfo {
  text: string
  chapterHref: string
  startOffset: number
  endOffset: number
  rect: {left: number; top: number; right: number; bottom: number; width: number; height: number}
}

export interface IframeMarkClickInfo {
  markId: string
  rect: IframeSelectionInfo['rect']
}

export interface RenderIframeAnnotationsOptions {
  isPaginated?: boolean
  isRtl?: boolean
}

export function scrollMarkIntoView(
  frameDoc: Document,
  element: HTMLElement,
  options: {isPaginated: boolean; isRtl?: boolean},
): boolean {
  if (!options.isPaginated) {
    element.scrollIntoView?.({block: 'center', inline: 'nearest'})
    return true
  }

  const scrollingElement = frameDoc.scrollingElement ?? frameDoc.body
  const pageWidth = scrollingElement?.clientWidth ?? 0
  if (!scrollingElement || pageWidth <= 0) {
    return false
  }

  const firstRect = element.getClientRects?.()[0] ?? element.getBoundingClientRect?.()
  if (!firstRect) {
    return false
  }

  const anchorOffset = firstRect.left + Math.min(Math.max(firstRect.width, 0), 4) * 0.5
  const contentX = scrollingElement.scrollLeft + anchorOffset
  const totalPages = Math.max(1, Math.ceil(scrollingElement.scrollWidth / pageWidth))
  const maxScroll = (totalPages - 1) * pageWidth
  let snapped = Math.floor(contentX / pageWidth) * pageWidth
  if (options.isRtl) {
    snapped = Math.max(-maxScroll, Math.min(0, snapped))
  } else {
    snapped = Math.max(0, Math.min(maxScroll, snapped))
  }
  scrollingElement.scrollLeft = snapped === 0 ? 0 : snapped
  return true
}

function mapIframeRectToViewport(
  rawRect: Pick<DOMRect, 'left' | 'top' | 'right' | 'bottom' | 'width' | 'height'>,
  iframeElement: HTMLIFrameElement,
): IframeSelectionInfo['rect'] {
  const frameRect = iframeElement.getBoundingClientRect()
  const wrapper = iframeElement.parentElement?.parentElement
  const scale = wrapper && wrapper.offsetWidth > 0 ? wrapper.getBoundingClientRect().width / wrapper.offsetWidth : 1
  return {
    left: frameRect.left + rawRect.left * scale,
    top: frameRect.top + rawRect.top * scale,
    right: frameRect.left + rawRect.right * scale,
    bottom: frameRect.top + rawRect.bottom * scale,
    width: rawRect.width * scale,
    height: rawRect.height * scale,
  }
}

export function applyIframeTypography(frameDoc: Document | undefined, typography: EpubTypographyState): void {
  if (!frameDoc?.head || !frameDoc.body) return
  let styleEl = frameDoc.getElementById('komelia-study-style') as HTMLStyleElement | null
  if (!styleEl) {
    styleEl = frameDoc.createElement('style')
    styleEl.id = 'komelia-study-style'
    frameDoc.head.appendChild(styleEl)
  }
  styleEl.textContent = `${ANNOTATION_MARK_CSS}\n${buildTypographyCss(typography, 'body')}`
  applyChineseConversionToRoot(frameDoc.body, typography.chineseConversion)
}

export function clearIframeAnnotations(root: Element | undefined | null): void {
  if (!root) return
  for (const mark of Array.from(root.querySelectorAll<HTMLElement>('[data-reader-mark-id], [data-komelia-search-mark]'))) {
    const parent = mark.parentNode
    if (!parent) continue
    while (mark.firstChild) {
      parent.insertBefore(mark.firstChild, mark)
    }
    parent.removeChild(mark)
    parent.normalize()
  }
}

function getBodyTextOffset(body: Element, targetNode: Node, targetOffset: number): number | undefined {
  const walker = body.ownerDocument.createTreeWalker(body, 4 /* NodeFilter.SHOW_TEXT */)
  let offset = 0
  let current = walker.nextNode()
  while (current) {
    if (current === targetNode) {
      return offset + targetOffset
    }
    offset += current.textContent?.length ?? 0
    current = walker.nextNode()
  }
  return undefined
}

function findBodyTextPosition(body: Element, targetOffset: number, edge: 'start' | 'end'): {node: Text; offset: number} | undefined {
  const walker = body.ownerDocument.createTreeWalker(body, 4 /* NodeFilter.SHOW_TEXT */)
  let remaining = targetOffset
  let current = walker.nextNode()
  while (current) {
    const text = current as Text
    const length = text.textContent?.length ?? 0
    if (remaining < length || (remaining === length && edge === 'end')) {
      return {node: text, offset: Math.max(0, remaining)}
    }
    remaining -= length
    current = walker.nextNode()
  }
  return undefined
}

function findRangeByNormalizedText(body: Element, needle: string, expected = 0): Range | undefined {
  const normalizedTarget = convertChineseText(needle.replace(/\s+/g, ' ').trim(), 'to_simplified')
  if (!normalizedTarget) return undefined
  const walker = body.ownerDocument.createTreeWalker(body, 4 /* NodeFilter.SHOW_TEXT */)
  const nodes: {node: Text; simplified: string; start: number}[] = []
  let combined = ''
  let node = walker.nextNode()
  while (node) {
    const textNode = node as Text
    const parentEl = textNode.parentElement
    if (parentEl && !parentEl.closest('script, style') && textNode.textContent) {
      const simplified = convertChineseText(textNode.textContent, 'to_simplified')
      nodes.push({node: textNode, simplified, start: combined.length})
      combined += simplified
    }
    node = walker.nextNode()
  }

  let matchIndex = nearestQuoteIndex(combined, normalizedTarget, expected)
  let matchLen = normalizedTarget.length
  if (matchIndex < 0 && normalizedTarget.length >= 10) {
    const prefix = normalizedTarget.slice(0, 10)
    matchIndex = nearestQuoteIndex(combined, prefix, expected)
    matchLen = prefix.length
  }
  if (matchIndex < 0) return undefined

  const endIndex = matchIndex + matchLen
  let startPos: {node: Text; offset: number} | undefined
  let endPos: {node: Text; offset: number} | undefined
  for (const item of nodes) {
    const itemEnd = item.start + item.simplified.length
    if (!startPos && matchIndex >= item.start && matchIndex < itemEnd) {
      startPos = {node: item.node, offset: matchIndex - item.start}
    }
    if (!endPos && endIndex >= item.start && endIndex <= itemEnd) {
      endPos = {node: item.node, offset: endIndex - item.start}
      break
    }
  }
  if (!startPos || !endPos) return undefined
  const range = body.ownerDocument.createRange()
  range.setStart(startPos.node, startPos.offset)
  range.setEnd(endPos.node, endPos.offset)
  return range
}

export function resolveIframeChapterHref(sources: {
  d2LocatorHref?: string
  documentBaseUri?: string
  currentLocationHref?: string
  requestedChapterHref?: string
}): string {
  const candidates = [
    sources.d2LocatorHref,
    sources.documentBaseUri && sources.documentBaseUri.includes('/resource/') ? sources.documentBaseUri : undefined,
    sources.currentLocationHref,
    sources.requestedChapterHref,
  ]
  for (const candidate of candidates) {
    const normalized = normalizeChapterHref(candidate || '')
    if (normalized) return normalized
  }
  return ''
}

export function renderIframeAnnotations(
  frameDoc: Document | undefined,
  annotations: KomgaReaderAnnotationDto[],
  currentChapterHref: string,
  activeSearchText?: string,
  focusAnnotationId?: string,
  options?: RenderIframeAnnotationsOptions,
): boolean {
  const body = frameDoc?.body
  if (!frameDoc || !body) return false
  clearIframeAnnotations(body)

  const targetHref = normalizeChapterHref(currentChapterHref)
  const chapterMarks = annotations
    .filter(item => normalizeChapterHref(item.chapterHref) === targetHref)
    .sort((a, b) => (b.startCharacter ?? 0) - (a.startCharacter ?? 0))
  const scrollOptions = {
    isPaginated: Boolean(options?.isPaginated),
    isRtl: Boolean(options?.isRtl),
  }

  let focused = false
  for (const annotation of chapterMarks) {
    try {
      let range: Range | undefined
      const start = chapterTextOffset(annotation)
      const length = annotation.endCharacter - annotation.startCharacter
      if (start >= 0 && length > 0) {
        const startPos = findBodyTextPosition(body, start, 'start')
        const endPos = findBodyTextPosition(body, start + length, 'end')
        if (startPos && endPos) {
          const candidate = frameDoc.createRange()
          candidate.setStart(startPos.node, startPos.offset)
          candidate.setEnd(endPos.node, endPos.offset)
          const candSimp = convertChineseText(candidate.toString().replace(/\s+/g, ' ').trim(), 'to_simplified')
          const savedSimp = convertChineseText(annotation.quoteText.replace(/\s+/g, ' ').trim(), 'to_simplified')
          if (candSimp && savedSimp && (candSimp === savedSimp || (savedSimp.length >= 8 && candSimp.includes(savedSimp.slice(0, 8))))) {
            range = candidate
          }
        }
      }
      if (!range) {
        range = findRangeByNormalizedText(body, annotation.quoteText, start)
      }
      if (!range) continue

      const created = wrapRangeTextNodes(frameDoc, range, isLast => {
        const mark = frameDoc.createElement('mark')
        mark.dataset.readerMarkId = annotation.id
        mark.dataset.readerMarkStyle = annotation.style || 'highlight'
        if (isLast) {
          mark.dataset.readerMarkEnd = 'true'
        }
        if (annotation.noteText?.trim()) {
          mark.dataset.hasNote = 'true'
        }
        mark.style.setProperty('--reader-mark-color', annotation.color || '#facc15')
        return mark
      })
      if (focusAnnotationId && annotation.id === focusAnnotationId && created.length > 0 && !activeSearchText?.trim()) {
        scrollMarkIntoView(frameDoc, created[0], scrollOptions)
        focused = true
      }
    } catch {
      // Best-effort annotation overlay inside Readium iframe.
    }
  }

  if (activeSearchText?.trim()) {
    try {
      const searchRange = findRangeByNormalizedText(body, activeSearchText)
      if (searchRange) {
        const created = wrapRangeTextNodes(frameDoc, searchRange, () => {
          const mark = frameDoc.createElement('mark')
          mark.dataset.komeliaSearchMark = 'true'
          return mark
        })
        if (created[0]) {
          scrollMarkIntoView(frameDoc, created[0], scrollOptions)
        }
      }
    } catch {
      // Ignore non-extractable search span
    }
  }
  return focused
}

export function computeIframeSelection(
  frameWindow: Window,
  iframeElement: HTMLIFrameElement,
  chapterHref: string,
): IframeSelectionInfo | undefined {
  const doc = frameWindow.document
  const selection = frameWindow.getSelection()
  const text = selection?.toString().trim() ?? ''
  if (!selection || !selection.rangeCount || !text || !doc.body) return undefined

  const range = selection.getRangeAt(0)
  const rawRect = range.getBoundingClientRect()
  if (!rawRect || (rawRect.width === 0 && rawRect.height === 0)) return undefined

  const startOffset = getBodyTextOffset(doc.body, range.startContainer, range.startOffset) ?? 0
  const endOffset = getBodyTextOffset(doc.body, range.endContainer, range.endOffset) ?? startOffset + text.length

  return {
    text,
    chapterHref: normalizeChapterHref(chapterHref),
    startOffset: Math.min(startOffset, endOffset),
    endOffset: Math.max(startOffset, endOffset),
    rect: mapIframeRectToViewport(rawRect, iframeElement),
  }
}

export function listenForIframeStudyEvents(
  frameWindow: Window,
  iframeElement: HTMLIFrameElement,
  chapterHrefProvider: () => string,
  callbacks: {
    onSelectionChange: (selection: IframeSelectionInfo | undefined) => void
    onMarkClick: (info: IframeMarkClickInfo) => void
    onSelectionDismissed?: () => void
  },
): () => void {
  const doc = frameWindow.document
  let timer: number | undefined
  let hadSelectionAtPointerDown = false

  const recordPointerStart = () => {
    hadSelectionAtPointerDown = Boolean(frameWindow.getSelection()?.toString().trim())
  }

  const clearPointerStart = () => {
    hadSelectionAtPointerDown = false
  }

  const handleSelection = () => {
    if (timer !== undefined) window.clearTimeout(timer)
    timer = window.setTimeout(() => {
      callbacks.onSelectionChange(computeIframeSelection(frameWindow, iframeElement, chapterHrefProvider()))
    }, 180)
  }

  const handleClick = (event: MouseEvent) => {
    const hasSelection = Boolean(frameWindow.getSelection()?.toString().trim())
    if (hasSelection) {
      hadSelectionAtPointerDown = false
      event.stopImmediatePropagation()
      return
    }
    if (hadSelectionAtPointerDown) {
      hadSelectionAtPointerDown = false
      event.stopImmediatePropagation()
      callbacks.onSelectionDismissed?.()
      return
    }
    const target = event.target as Element | null
    const mark = target?.closest?.<HTMLElement>('[data-reader-mark-id]')
    const markId = mark?.dataset?.readerMarkId
    if (!mark || !markId) return
    event.preventDefault()
    event.stopImmediatePropagation()
    callbacks.onMarkClick({
      markId,
      rect: mapIframeRectToViewport(mark.getBoundingClientRect(), iframeElement),
    })
  }

  frameWindow.addEventListener('pointerdown', recordPointerStart, {capture: true, passive: true})
  frameWindow.addEventListener('touchstart', recordPointerStart, {capture: true, passive: true})
  frameWindow.addEventListener('pointercancel', clearPointerStart, {capture: true, passive: true})
  frameWindow.addEventListener('touchcancel', clearPointerStart, {capture: true, passive: true})
  doc.addEventListener('selectionchange', handleSelection)
  // Attach capture listeners on frameWindow so they execute before D2Reader's document capture handleLinks listener.
  frameWindow.addEventListener('click', handleClick, true)

  return () => {
    if (timer !== undefined) window.clearTimeout(timer)
    frameWindow.removeEventListener('pointerdown', recordPointerStart, true)
    frameWindow.removeEventListener('touchstart', recordPointerStart, true)
    frameWindow.removeEventListener('pointercancel', clearPointerStart, true)
    frameWindow.removeEventListener('touchcancel', clearPointerStart, true)
    doc.removeEventListener('selectionchange', handleSelection)
    frameWindow.removeEventListener('click', handleClick, true)
  }
}
