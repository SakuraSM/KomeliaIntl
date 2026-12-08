import assert from 'node:assert/strict'
import {readFile} from 'node:fs/promises'
import {test} from 'node:test'
import ts from 'typescript'

const sharedDirUrl = new URL('../../shared/', import.meta.url).href
const rawSource = await readFile(new URL('../src/functions/epubSearch.ts', import.meta.url), 'utf8')
const rewrittenSource = rawSource.replaceAll('../../../shared/', sharedDirUrl)
const compiled = ts.transpileModule(rewrittenSource, {compilerOptions: {module: ts.ModuleKind.ESNext}}).outputText
const {extractPlainTextFromXhtml, searchChapterSources} = await import(
  `data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`
)

test('extractPlainTextFromXhtml strips markup and collapses whitespace', () => {
  const html = '<html><head><style>p{}</style></head><body><h1>第一章</h1><p>海风   吹过灯塔。</p></body></html>'
  assert.equal(extractPlainTextFromXhtml(html), '第一章 海风 吹过灯塔。')
})

test('searchChapterSources matches across Simplified and Traditional variants', () => {
  const sources = [
    {
      href: 'http://127.0.0.1:25600/api/v1/books/b1/resource/OEBPS/ch1.xhtml',
      title: '第一章 潮汐',
      plainText: '远方的燈塔在海霧中發光，守夜人翻開日曆。',
    },
    {
      href: 'http://127.0.0.1:25600/api/v1/books/b1/resource/OEBPS/ch2.xhtml',
      title: '第二章 航行',
      plainText: '灯塔指引归航的方向。',
    },
  ]

  const hits = searchChapterSources(sources, '灯塔')
  assert.equal(hits.length, 2)
  assert.equal(hits[0].normalizedHref, 'OEBPS/ch1.xhtml')
  assert.equal(hits[0].matchText, '燈塔')
  assert.equal(hits[1].normalizedHref, 'OEBPS/ch2.xhtml')
  assert.equal(hits[1].matchText, '灯塔')

  const noteHits = searchChapterSources(sources, '日历')
  assert.equal(noteHits.length, 1)
  assert.equal(noteHits[0].matchText, '日曆')
})
