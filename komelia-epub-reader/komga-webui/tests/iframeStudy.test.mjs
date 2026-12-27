import assert from 'node:assert/strict'
import {readFile} from 'node:fs/promises'
import {test} from 'node:test'
import ts from 'typescript'

const sharedDirUrl = new URL('../../shared/', import.meta.url).href
const rawSource = await readFile(new URL('../src/functions/iframeStudy.ts', import.meta.url), 'utf8')
const rewrittenSource = rawSource
  .replaceAll('../../../shared/', sharedDirUrl)
  .replace("import type {KomgaReaderAnnotationDto} from '@/external'", '')
const compiled = ts.transpileModule(rewrittenSource, {compilerOptions: {module: ts.ModuleKind.ESNext}}).outputText
const {
  applyIframeTypography,
  listenForIframeStudyEvents,
  renderIframeAnnotations,
  resolveIframeChapterHref,
  scrollMarkIntoView,
} = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

test('applyIframeTypography injects study stylesheet and converts iframe body text reversibly', () => {
  const appended = []
  let existingStyle = null
  const textNode = {
    nodeValue: '海风吹过灯塔',
    parentElement: {
      closest: () => null,
    },
  }
  let walked = false
  const frameDoc = {
    head: {
      appendChild(el) {
        existingStyle = el
        appended.push(el)
      },
    },
    body: {
      ownerDocument: {
        createTreeWalker() {
          walked = false
          return {
            nextNode() {
              if (!walked) {
                walked = true
                return textNode
              }
              return null
            },
          }
        },
      },
    },
    getElementById(id) {
      return id === 'komelia-study-style' ? existingStyle : null
    },
    createElement() {
      return {id: '', textContent: ''}
    },
  }
  frameDoc.body.ownerDocument = {
    ...frameDoc.body.ownerDocument,
    ...frameDoc,
  }

  applyIframeTypography(frameDoc, {
    paragraphSpacingEm: 1.4,
    firstLineIndent: true,
    letterSpacingEm: 0.06,
    textAlign: 'justify',
    chineseConversion: 'to_traditional',
  })

  assert.equal(appended.length, 1)
  assert.ok(existingStyle.textContent.includes('margin-block-end: 1.4em'))
  assert.ok(existingStyle.textContent.includes('text-indent: 2em'))
  assert.ok(existingStyle.textContent.includes('text-align: justify'))
  assert.equal(textNode.nodeValue, '海風吹過燈塔')

  applyIframeTypography(frameDoc, {
    paragraphSpacingEm: 0.6,
    firstLineIndent: false,
    letterSpacingEm: 0,
    textAlign: 'start',
    chineseConversion: 'none',
  })

  assert.equal(appended.length, 1)
  assert.equal(textNode.nodeValue, '海风吹过灯塔')
})

test('resolveIframeChapterHref skips about:blank and prioritizes active locator/resource href', () => {
  assert.equal(
    resolveIframeChapterHref({
      d2LocatorHref: 'http://127.0.0.1:25600/api/v1/books/b1/resource/OEBPS/ch2.xhtml#p1',
      documentBaseUri: 'about:blank',
      currentLocationHref: '',
      requestedChapterHref: '',
    }),
    'OEBPS/ch2.xhtml',
  )
  assert.equal(
    resolveIframeChapterHref({
      d2LocatorHref: '',
      documentBaseUri: 'http://komelia/komga.html',
      currentLocationHref: '',
      requestedChapterHref: 'http://127.0.0.1:25600/api/v1/books/b1/resource/OEBPS/ch3.xhtml',
    }),
    'OEBPS/ch3.xhtml',
  )
  assert.equal(
    resolveIframeChapterHref({
      d2LocatorHref: '',
      documentBaseUri: 'http://127.0.0.1:25600/api/v1/books/b1/resource/OEBPS/ch4.xhtml',
      currentLocationHref: '',
      requestedChapterHref: '',
    }),
    'OEBPS/ch4.xhtml',
  )
})

test('renderIframeAnnotations renders and scrolls to focused annotation immediately', () => {
  const textNode = {
    nodeType: 3,
    nodeValue: '沿着通往崖顶的石阶往上走，风声会先于海浪抵达耳边。',
    textContent: '沿着通往崖顶的石阶往上走，风声会先于海浪抵达耳边。',
    parentNode: null,
    parentElement: { closest: () => null },
  }
  const inserted = []
  const scrollCalls = []
  const body = {
    ownerDocument: null,
    querySelectorAll: () => [],
  }
  textNode.parentNode = {
    insertBefore(newNode) {
      inserted.push(newNode)
    },
    removeChild() {},
    normalize() {},
  }
  textNode.splitText = (offset) => {
    const rightText = textNode.nodeValue.slice(offset)
    textNode.nodeValue = textNode.nodeValue.slice(0, offset)
    textNode.textContent = textNode.nodeValue
    return {
      nodeType: 3,
      nodeValue: rightText,
      textContent: rightText,
      parentNode: textNode.parentNode,
      parentElement: textNode.parentElement,
      splitText(nextOffset) {
        const tail = this.nodeValue.slice(nextOffset)
        this.nodeValue = this.nodeValue.slice(0, nextOffset)
        this.textContent = this.nodeValue
        return {
          nodeType: 3,
          nodeValue: tail,
          textContent: tail,
          parentNode: textNode.parentNode,
          parentElement: textNode.parentElement,
        }
      },
    }
  }
  const doc = {
    body,
    createTreeWalker() {
      let consumed = false
      return {
        nextNode() {
          if (consumed) return null
          consumed = true
          return textNode
        },
      }
    },
    createRange() {
      return {
        startContainer: null,
        startOffset: 0,
        endContainer: null,
        endOffset: 0,
        commonAncestorContainer: { nodeType: 1, parentElement: body },
        setStart(n, o) {
          this.startContainer = n
          this.startOffset = o
        },
        setEnd(n, o) {
          this.endContainer = n
          this.endOffset = o
          if (n === this.startContainer) {
            this.commonAncestorContainer = n
          }
        },
        toString() {
          return this.startContainer === this.endContainer
            ? (this.startContainer.nodeValue || '').slice(this.startOffset, this.endOffset)
            : ''
        },
      }
    },
    createElement() {
      const styleMap = {}
      return {
        dataset: {},
        style: {
          setProperty(k, v) { styleMap[k] = v },
          getPropertyValue(k) { return styleMap[k] },
        },
        appendChild() {},
        scrollIntoView(options) { scrollCalls.push(options) },
      }
    },
  }
  body.ownerDocument = doc

  const focused = renderIframeAnnotations(
    doc,
    [
      {
        id: 'note-1',
        bookId: 'book-1',
        chapterHref: 'OEBPS/ch2.xhtml',
        chapterTitle: '其二',
        quoteText: '风声会先于海浪抵达耳边',
        noteText: '批注内容',
        color: '#60a5fa',
        style: 'wavy',
        startCharacter: 0,
        endCharacter: 0,
        createdAt: 1,
        updatedAt: 1,
      },
    ],
    'OEBPS/ch2.xhtml',
    undefined,
    'note-1',
  )

  assert.equal(focused, true)
  assert.deepEqual(scrollCalls, [{block: 'center', inline: 'nearest'}])
  assert.ok(inserted.some(el => el.dataset.readerMarkId === 'note-1' && el.dataset.readerMarkStyle === 'wavy'))
})

function makeMockDocumentForHighlight({scrollLeft = 0, clientWidth = 400, scrollWidth = 1200, rects, boundingRect}) {
  const textNode = {
    nodeType: 3,
    nodeValue: '沿着通往崖顶的石阶往上走，风声会先于海浪抵达耳边。',
    textContent: '沿着通往崖顶的石阶往上走，风声会先于海浪抵达耳边。',
    parentNode: null,
    parentElement: {closest: () => null},
  }
  const scrollIntoViewCalls = []
  const scrollingElement = {scrollLeft, clientWidth, scrollWidth}
  const body = {ownerDocument: null, querySelectorAll: () => []}
  textNode.parentNode = {
    insertBefore() {},
    removeChild() {},
    normalize() {},
  }
  textNode.splitText = (offset) => {
    const rightText = textNode.nodeValue.slice(offset)
    textNode.nodeValue = textNode.nodeValue.slice(0, offset)
    textNode.textContent = textNode.nodeValue
    return {
      nodeType: 3,
      nodeValue: rightText,
      textContent: rightText,
      parentNode: textNode.parentNode,
      parentElement: textNode.parentElement,
      splitText(nextOffset) {
        const tail = this.nodeValue.slice(nextOffset)
        this.nodeValue = this.nodeValue.slice(0, nextOffset)
        this.textContent = this.nodeValue
        return {
          nodeType: 3,
          nodeValue: tail,
          textContent: tail,
          parentNode: textNode.parentNode,
          parentElement: textNode.parentElement,
        }
      },
    }
  }
  const doc = {
    body,
    scrollingElement,
    createTreeWalker() {
      let consumed = false
      return {
        nextNode() {
          if (consumed) {
            return null
          }
          consumed = true
          return textNode
        },
      }
    },
    createRange() {
      return {
        startContainer: null,
        startOffset: 0,
        endContainer: null,
        endOffset: 0,
        commonAncestorContainer: {nodeType: 1, parentElement: body},
        setStart(n, o) {
          this.startContainer = n
          this.startOffset = o
        },
        setEnd(n, o) {
          this.endContainer = n
          this.endOffset = o
          if (n === this.startContainer) {
            this.commonAncestorContainer = n
          }
        },
        toString() {
          return this.startContainer === this.endContainer
            ? (this.startContainer.nodeValue || '').slice(this.startOffset, this.endOffset)
            : ''
        },
      }
    },
    createElement() {
      const styleMap = {}
      return {
        dataset: {},
        style: {
          setProperty(k, v) { styleMap[k] = v },
          getPropertyValue(k) { return styleMap[k] },
        },
        appendChild() {},
        getClientRects: () => rects,
        getBoundingClientRect: () => boundingRect,
        scrollIntoView(options) { scrollIntoViewCalls.push(options) },
      }
    },
  }
  body.ownerDocument = doc
  return {doc, scrollingElement, scrollIntoViewCalls}
}

test('scrollMarkIntoView snaps paginated LTR to exact column boundaries and uses first client rect', () => {
  const {doc, scrollingElement, scrollIntoViewCalls} = makeMockDocumentForHighlight({
    scrollLeft: 175,
    clientWidth: 400,
    scrollWidth: 1200,
    rects: [{left: 300, width: 40}, {left: 720, width: 60}],
    boundingRect: {left: 100, width: 680},
  })
  const el = {
    getClientRects: () => [{left: 300, width: 40}, {left: 720, width: 60}],
    getBoundingClientRect: () => ({left: 100, width: 680}),
    scrollIntoView(options) { scrollIntoViewCalls.push(options) },
  }

  assert.equal(scrollMarkIntoView(doc, el, {isPaginated: true, isRtl: false}), true)
  assert.equal(scrollingElement.scrollLeft, 400)
  assert.equal(scrollingElement.scrollLeft % scrollingElement.clientWidth, 0)
  assert.equal(scrollIntoViewCalls.length, 0)

  // Clamps to final page
  el.getClientRects = () => [{left: 980, width: 30}]
  assert.equal(scrollMarkIntoView(doc, el, {isPaginated: true, isRtl: false}), true)
  assert.equal(scrollingElement.scrollLeft, 800)
  assert.equal(scrollIntoViewCalls.length, 0)
})

test('scrollMarkIntoView snaps paginated RTL to negative column multiples and normalizes -0', () => {
  const {doc, scrollingElement, scrollIntoViewCalls} = makeMockDocumentForHighlight({
    scrollLeft: -150,
    clientWidth: 400,
    scrollWidth: 1200,
  })
  const el = {
    getClientRects: () => [{left: -100, width: 40}],
    getBoundingClientRect: () => ({left: -100, width: 40}),
    scrollIntoView(options) { scrollIntoViewCalls.push(options) },
  }
  assert.equal(scrollMarkIntoView(doc, el, {isPaginated: true, isRtl: true}), true)
  assert.equal(scrollingElement.scrollLeft, -400)
  assert.equal(scrollIntoViewCalls.length, 0)

  scrollingElement.scrollLeft = -400
  el.getClientRects = () => [{left: 500, width: 40}]
  assert.equal(scrollMarkIntoView(doc, el, {isPaginated: true, isRtl: true}), true)
  assert.equal(Object.is(scrollingElement.scrollLeft, 0), true)

  scrollingElement.scrollLeft = -400
  el.getClientRects = () => [{left: -1100, width: 20}]
  assert.equal(scrollMarkIntoView(doc, el, {isPaginated: true, isRtl: true}), true)
  assert.equal(scrollingElement.scrollLeft, -800)
})

test('renderIframeAnnotations snaps focused annotation and search highlight in paginated mode without scrollIntoView', () => {
  const focusMock = makeMockDocumentForHighlight({
    scrollLeft: 120,
    clientWidth: 400,
    scrollWidth: 1200,
    rects: [{left: 360, width: 40}],
    boundingRect: {left: 360, width: 40},
  })
  const focused = renderIframeAnnotations(
    focusMock.doc,
    [
      {
        id: 'note-paginated',
        bookId: 'book-1',
        chapterHref: 'OEBPS/ch2.xhtml',
        chapterTitle: '其二',
        quoteText: '风声会先于海浪抵达耳边',
        noteText: '',
        color: '#facc15',
        style: 'highlight',
        startCharacter: 0,
        endCharacter: 0,
        createdAt: 1,
        updatedAt: 1,
      },
    ],
    'OEBPS/ch2.xhtml',
    undefined,
    'note-paginated',
    {isPaginated: true, isRtl: false},
  )
  assert.equal(focused, true)
  assert.equal(focusMock.scrollingElement.scrollLeft, 400)
  assert.equal(focusMock.scrollIntoViewCalls.length, 0)

  const searchMock = makeMockDocumentForHighlight({
    scrollLeft: 95,
    clientWidth: 400,
    scrollWidth: 1200,
    rects: [{left: 350, width: 40}],
    boundingRect: {left: 350, width: 40},
  })
  renderIframeAnnotations(
    searchMock.doc,
    [],
    'OEBPS/ch2.xhtml',
    '风声会先于海浪抵达耳边',
    undefined,
    {isPaginated: true, isRtl: false},
  )
  assert.equal(searchMock.scrollingElement.scrollLeft, 400)
  assert.equal(searchMock.scrollIntoViewCalls.length, 0)
})

test('listenForIframeStudyEvents attaches capture listeners to frameWindow, intercepts marks, and suppresses selection dismissal taps', () => {
  const winListeners = new Map()
  const docListeners = new Map()
  let selectedText = ''

  const makeTargetHost = (map) => ({
    addEventListener(type, fn, opts) {
      map.set(type, {fn, capture: typeof opts === 'boolean' ? opts : Boolean(opts?.capture)})
    },
    removeEventListener(type, fn, capture) {
      const existing = map.get(type)
      if (existing && existing.fn === fn && existing.capture === Boolean(capture)) {
        map.delete(type)
      }
    },
  })

  const frameDoc = {
    ...makeTargetHost(docListeners),
    body: {},
  }
  const frameWindow = {
    ...makeTargetHost(winListeners),
    document: frameDoc,
    getSelection: () => ({toString: () => selectedText}),
    setTimeout,
    clearTimeout,
  }
  const iframeElement = {
    getBoundingClientRect: () => ({left: 20, top: 40, width: 300, height: 600}),
    parentElement: {
      parentElement: {
        offsetWidth: 300,
        getBoundingClientRect: () => ({width: 600}),
      },
    },
  }

  const markClicks = []
  let dismissals = 0
  const dispose = listenForIframeStudyEvents(frameWindow, iframeElement, () => 'OEBPS/ch2.xhtml', {
    onSelectionChange() {},
    onMarkClick(info) { markClicks.push(info) },
    onSelectionDismissed() { dismissals += 1 },
  })

  assert.equal(winListeners.get('click')?.capture, true)
  assert.equal(winListeners.get('pointerdown')?.capture, true)
  assert.equal(winListeners.get('touchstart')?.capture, true)
  assert.equal(docListeners.has('click'), false)
  assert.equal(docListeners.has('selectionchange'), true)

  const makeClickEvent = (target) => {
    let prevented = 0
    let stopped = 0
    return {
      target,
      preventDefault() { prevented += 1 },
      stopImmediatePropagation() { stopped += 1 },
      get prevented() { return prevented },
      get stopped() { return stopped },
    }
  }

  const markEl = {
    dataset: {readerMarkId: 'ann-42'},
    getBoundingClientRect: () => ({left: 10, top: 20, right: 50, bottom: 36, width: 40, height: 16}),
    closest(selector) { return selector === '[data-reader-mark-id]' ? markEl : null },
  }

  // Tapping a highlight mark without active selection opens mark popover without bubbling clickThrough.
  const markClickEv = makeClickEvent(markEl)
  winListeners.get('pointerdown').fn()
  winListeners.get('click').fn(markClickEv)
  assert.equal(markClickEv.prevented, 1)
  assert.equal(markClickEv.stopped, 1)
  assert.equal(markClicks.length, 1)
  assert.equal(markClicks[0].markId, 'ann-42')
  // Scale = 600 / 300 = 2, iframe offset = (20, 40)
  assert.deepEqual(markClicks[0].rect, {
    left: 40,
    top: 80,
    right: 120,
    bottom: 112,
    width: 80,
    height: 32,
  })

  // Tapping to dismiss an active selection suppresses clickThrough (even over a mark) and does not call preventDefault.
  selectedText = 'selected text'
  winListeners.get('pointerdown').fn()
  selectedText = ''
  const dismissEv = makeClickEvent(markEl)
  winListeners.get('click').fn(dismissEv)
  assert.equal(dismissEv.prevented, 0)
  assert.equal(dismissEv.stopped, 1)
  assert.equal(dismissals, 1)
  assert.equal(markClicks.length, 1)

  // Clicking while selection still remains non-collapsed also stops click propagation cleanly.
  selectedText = 'still selected'
  winListeners.get('pointerdown').fn()
  const activeSelEv = makeClickEvent(markEl)
  winListeners.get('click').fn(activeSelEv)
  assert.equal(activeSelEv.prevented, 0)
  assert.equal(activeSelEv.stopped, 1)
  assert.equal(dismissals, 1)
  assert.equal(markClicks.length, 1)

  dispose()
  assert.equal(winListeners.size, 0)
  assert.equal(docListeners.size, 0)
})

test('a repeated TTU quote in a later paragraph resolves nearest its chapter offset', () => {
  const {doc} = makeMockDocumentForHighlight({rects: [], boundingRect: {left: 0, width: 10}})
  const text = doc.createTreeWalker().nextNode()
  text.nodeValue = text.textContent = 'Marker one.  Marker two.'
  renderIframeAnnotations(doc, [{
    id: 'book:chapter.xhtml:12:18:1234', bookId: 'book', chapterHref: 'chapter.xhtml',
    startCharacter: 1012, endCharacter: 1018, quoteText: 'Marker', createdAt: 1234,
  }], 'chapter.xhtml')
  assert.equal(text.nodeValue, 'Marker one.  ')
})
