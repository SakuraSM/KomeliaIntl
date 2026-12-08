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
const {applyIframeTypography} = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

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
