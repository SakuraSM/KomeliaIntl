import assert from 'node:assert/strict'
import {readFile} from 'node:fs/promises'
import {test} from 'node:test'
import ts from 'typescript'

const source = await readFile(new URL('../src/functions/jumpHistory.ts', import.meta.url), 'utf8')
const compiled = ts.transpileModule(source, {compilerOptions: {module: ts.ModuleKind.ESNext}}).outputText
const {KomgaJumpHistory} = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`)

test('records TOC jump locator and restores once', () => {
  const history = new KomgaJumpHistory(4)
  const origin = {href: 'chapter1.xhtml', locations: {progression: 0.42, position: 12}}
  assert.ok(history.recordJump(origin, 'chapter5.xhtml'))
  assert.equal(history.returnLocator?.href, 'chapter1.xhtml')

  const restored = history.consumeReturn()
  assert.equal(restored?.href, 'chapter1.xhtml')
  assert.equal(restored?.locations?.progression, 0.42)
  assert.equal(history.returnLocator, null)
  assert.equal(history.consumeReturn(), null)
})

test('auto-dismisses after sequential reading or explicit dismiss', () => {
  const history = new KomgaJumpHistory(3)
  history.recordJump({href: 'ch1.xhtml', locations: {progression: 0.1}}, 'ch4.xhtml')
  history.onLocationObserved({href: 'ch4.xhtml', locations: {progression: 0.2}})
  history.onLocationObserved({href: 'ch4.xhtml', locations: {progression: 0.3}})
  history.onLocationObserved({href: 'ch4.xhtml', locations: {progression: 0.4}})
  assert.notEqual(history.returnLocator, null)

  history.onLocationObserved({href: 'ch4.xhtml', locations: {progression: 0.5}})
  assert.equal(history.returnLocator, null)

  history.recordJump({href: 'ch2.xhtml', locations: {progression: 0.5}}, 'ch6.xhtml')
  history.dismiss()
  assert.equal(history.returnLocator, null)
})
