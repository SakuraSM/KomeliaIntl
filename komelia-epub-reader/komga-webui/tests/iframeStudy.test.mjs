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
const {applyIframeTypography, renderIframeAnnotations, resolveIframeChapterHref} = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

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
  let scrolled = 0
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
        scrollIntoView() { scrolled += 1 },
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
  assert.equal(scrolled, 1)
  assert.ok(inserted.some(el => el.dataset.readerMarkId === 'note-1' && el.dataset.readerMarkStyle === 'wavy'))
})
