import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyImeBottomInset,
  createViewportGuard,
  normalizeChromeAppearance,
  parseImeBottomCommand,
  refreshChromeAppearance,
  resolveReaderViewportDimensions,
  shouldSuppressImeViewportResize,
} from '../../shared/chrome-appearance.mjs';

test('old hosts and unknown appearance values preserve classic reader controls', () => {
  for (const value of [undefined, null, {}, {surfaceStyle:'FUTURE'}]) {
    assert.equal(normalizeChromeAppearance(value).surface, 'classic');
  }
});

test('transparency and renderer fallbacks keep the explicit app theme', () => {
  for (const theme of ['LIGHT','DARK','DARKER']) {
    assert.deepEqual(normalizeChromeAppearance({surfaceStyle:'LIQUID_GLASS', theme}), {surface:'glass',theme,reducedMotion:false});
    assert.equal(normalizeChromeAppearance({surfaceStyle:'LIQUID_GLASS', theme, reduceTransparency:true}).surface, 'solid');
    assert.equal(normalizeChromeAppearance({surfaceStyle:'LIQUID_GLASS', theme, renderingSupported:false}).surface, 'solid');
  }
});

test('appearance bridge updates only chrome attributes and handles older hosts', async () => {
  const root = {dataset:{publicationTheme:'sepia',readingLocation:'chapter2#paragraph4'}};
  const result = await refreshChromeAppearance({getChromeAppearance:async()=>({result:{surfaceStyle:'LIQUID_GLASS',theme:'LIGHT',reducedMotion:true}})},root);
  assert.equal(result.surface,'glass');
  assert.equal(root.dataset.komeliaTheme,'LIGHT');
  assert.equal(root.dataset.komeliaReducedMotion,'true');
  assert.equal(root.dataset.publicationTheme,'sepia');
  assert.equal(root.dataset.readingLocation,'chapter2#paragraph4');
  await refreshChromeAppearance({},root);
  assert.equal(root.dataset.komeliaSurface,'classic');
  await refreshChromeAppearance({getChromeAppearance:async()=>{throw new Error('old bridge');}},root);
  assert.equal(root.dataset.komeliaSurface,'classic');
});

test('an unresponsive optional bridge cannot block the reader', async () => {
  const root = {dataset:{}};
  const result = await refreshChromeAppearance({getChromeAppearance:()=>new Promise(()=>{})},root);
  assert.equal(result.surface,'classic');
});

test('only an explicitly identified Mac host enables Mac chrome', async () => {
  const root = {dataset:{publicationTheme:'sepia'}};
  await refreshChromeAppearance({getChromeAppearance:async()=>({result:{isMacOS:true}})},root);
  assert.equal(root.dataset.komeliaPlatform, 'macos');
  assert.equal(root.dataset.publicationTheme, 'sepia');
  await refreshChromeAppearance({},root);
  assert.equal(root.dataset.komeliaPlatform, undefined);
});

test('Android chrome is selected from the host without changing the reading theme', async () => {
  const vars = new Map();
  const root = {
    dataset:{publicationTheme:'sepia'},
    style: {
      setProperty: (k, v) => vars.set(k, v),
      removeProperty: (k) => vars.delete(k),
    },
  };
  await refreshChromeAppearance({getChromeAppearance:async()=>({result:{isAndroid:true, safeTopDp:36, safeBottomDp:18}})},root);
  assert.equal(root.dataset.komeliaPlatform, 'android');
  assert.equal(root.dataset.publicationTheme, 'sepia');
  assert.equal(vars.get('--komelia-safe-top'), '36px');
  assert.equal(vars.get('--komelia-safe-bottom'), '18px');
  await refreshChromeAppearance({},root);
  assert.equal(root.dataset.komeliaPlatform, undefined);
  assert.equal(vars.has('--komelia-safe-top'), false);
  assert.equal(vars.has('--komelia-safe-bottom'), false);
});

test('IME bottom commands parse, apply, and clear overlay insets without touching reader dimensions', async () => {
  assert.equal(parseImeBottomCommand('ime_bottom:320'), 320);
  assert.equal(parseImeBottomCommand('ime_bottom:0'), 0);
  assert.equal(parseImeBottomCommand('page_next'), null);
  assert.equal(parseImeBottomCommand('ime_bottom:-1'), null);
  assert.equal(parseImeBottomCommand(null), null);

  const vars = new Map();
  const root = {
    dataset: {publicationTheme: 'sepia'},
    style: {
      setProperty: (k, v) => vars.set(k, v),
      removeProperty: (k) => vars.delete(k),
    },
  };

  assert.equal(applyImeBottomInset(312.4, root), 312);
  assert.equal(vars.get('--komelia-ime-bottom'), '312px');
  assert.equal(root.dataset.komeliaImeOpen, 'true');

  assert.equal(applyImeBottomInset(0, root), 0);
  assert.equal(vars.has('--komelia-ime-bottom'), false);
  assert.equal(root.dataset.komeliaImeOpen, undefined);

  await refreshChromeAppearance(
    {getChromeAppearance: async () => ({result: {isAndroid: true, safeTopDp: 24, safeBottomDp: 16, imeBottomDp: 296}})},
    root,
  );
  assert.equal(vars.get('--komelia-ime-bottom'), '296px');
  assert.equal(root.dataset.komeliaImeOpen, 'true');

  await refreshChromeAppearance({}, root);
  assert.equal(vars.has('--komelia-ime-bottom'), false);
  assert.equal(root.dataset.komeliaImeOpen, undefined);
});

test('viewport resize suppression and TTU dimension resolver ignore IME height shrinkage while allowing real resizes', () => {
  assert.equal(shouldSuppressImeViewportResize({imeActive: true, modalOpen: false, width: 412, previousWidth: 412}), true);
  assert.equal(shouldSuppressImeViewportResize({imeActive: false, modalOpen: true, width: 412, previousWidth: 412}), true);
  assert.equal(shouldSuppressImeViewportResize({imeActive: true, modalOpen: true, width: 915, previousWidth: 412}), false);
  assert.equal(shouldSuppressImeViewportResize({imeActive: false, modalOpen: false, width: 412, previousWidth: 412}), false);

  const stable = {width: 412, height: 915};
  assert.deepEqual(
    resolveReaderViewportDimensions(
      {windowWidth: 412, windowHeight: 590, visualWidth: 412, visualHeight: 590, imeActive: true, noteModalOpen: true},
      stable,
    ),
    stable,
  );
  assert.deepEqual(
    resolveReaderViewportDimensions(
      {windowWidth: 412, windowHeight: 915, visualWidth: 412, visualHeight: 590, imeActive: false, noteModalOpen: false},
      stable,
    ),
    stable,
  );
  assert.deepEqual(
    resolveReaderViewportDimensions(
      {windowWidth: 915, windowHeight: 412, visualWidth: 915, visualHeight: 240, imeActive: true, noteModalOpen: true},
      stable,
    ),
    {width: 915, height: 412},
  );
  assert.deepEqual(
    resolveReaderViewportDimensions(
      {windowWidth: 1024, windowHeight: 640, visualWidth: 1024, visualHeight: 640, imeActive: false, noteModalOpen: false},
      {width: 1024, height: 768},
    ),
    {width: 1024, height: 640},
  );
});

test('a delayed appearance reply cannot undo a newer IME open or close', async () => {
  for (const [oldHeight, latest] of [[0, 320], [320, 0]]) {
    const root = {dataset: {}};
    let reply;
    const request = refreshChromeAppearance({
      getChromeAppearance: () => new Promise(resolve => { reply = resolve; }),
    }, root);
    applyImeBottomInset(latest, root);
    reply({result: {imeBottomDp: oldHeight}});
    await request;
    assert.equal(root.dataset.komeliaImeOpen, latest ? 'true' : undefined);
  }
});

test('late height restoration does not expose the keyboard-sized layout', () => {
  const guard = createViewportGuard(() => assert.fail('unexpected deferred resize'));
  for (let i = 0; i < 20; i++) {
    guard.hold({width: 412, height: 915});
    assert.equal(guard.blocked(true, 412, 590), true);
    assert.equal(guard.blocked(false, 412, 590), true);
    assert.equal(guard.blocked(false, 412, 870), true);
    assert.equal(guard.blocked(false, 412, 915), false);
  }
  guard.hold({width: 412, height: 915});
  assert.equal(guard.blocked(true, 915, 412), false);
});
