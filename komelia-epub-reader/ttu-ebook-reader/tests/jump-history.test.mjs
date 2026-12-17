import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {test} from 'node:test';
import ts from 'typescript';

const source = await readFile(new URL('../src/lib/functions/jump-history.ts', import.meta.url), 'utf8');
const compiled = ts.transpileModule(source, {compilerOptions: {module: ts.ModuleKind.ESNext}}).outputText;
const {TtuJumpHistory} = await import(`data:text/javascript;base64,${Buffer.from(compiled).toString('base64')}`);

test('records significant jump or forced TOC jump and restores once', () => {
  const history = new TtuJumpHistory(250, 4);
  assert.equal(history.recordJump(100, 180), null);
  assert.equal(history.targetCharCount, null);

  assert.equal(history.recordJump(100, 1500), 100);
  assert.equal(history.consumeReturn(), 100);
  assert.equal(history.targetCharCount, null);
  assert.equal(history.consumeReturn(), null);

  assert.equal(history.recordJump(420, 460, true), 420);
  assert.equal(history.targetCharCount, 420);
});

test('auto-dismisses after sequential reading turns or explicit dismiss', () => {
  const history = new TtuJumpHistory(250, 3);
  history.recordJump(200, 3000);
  history.onProgressObserved(3120);
  history.onProgressObserved(3240);
  assert.equal(history.targetCharCount, 200);

  history.onProgressObserved(3360);
  assert.equal(history.targetCharCount, null);

  history.recordJump(0, 2000);
  history.dismiss();
  assert.equal(history.targetCharCount, null);
});
