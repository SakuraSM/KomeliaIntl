import test from 'node:test';
import assert from 'node:assert/strict';
import {normalizeChromeAppearance, refreshChromeAppearance} from '../../shared/chrome-appearance.mjs';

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
