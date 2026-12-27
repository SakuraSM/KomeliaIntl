import assert from 'node:assert/strict'
import {test} from 'node:test'
import {readFile} from 'node:fs/promises'
import ts from 'typescript'

const source = await readFile(new URL('../src/functions/readingProgress.ts', import.meta.url), 'utf8')
const {outputText} = ts.transpileModule(source, {compilerOptions: {module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022}})
const {ReadingProgressWriter} = await import('data:text/javascript;base64,' + Buffer.from(outputText).toString('base64'))
const position = index => ({locator: {href: 'book', locations: {position: index}}})

test('queued turns coalesce and the final position is durable before exit', async () => {
  const writes = []
  let release
  const writer = new ReadingProgressWriter(async progress => {
    writes.push(progress.locator.locations.position)
    if (writes.length === 1) await new Promise(resolve => {release = resolve})
  })
  for (const n of [8, 9, 10, 7, 7]) writer.offer(position(n))
  const done = writer.flush()
  assert.deepEqual(writes, [8])
  release()
  await done
  writer.offer(position(7))
  await writer.flush()
  assert.deepEqual(writes, [8, 7])
})

test('failed final position is retained for retry', async () => {
  let attempts = 0
  const writer = new ReadingProgressWriter(async () => {
    if (++attempts === 1) throw new Error('offline')
  })
  writer.offer(position(2))
  await assert.rejects(writer.flush(), /offline/)
  await writer.flush()
  assert.equal(attempts, 2)
})
