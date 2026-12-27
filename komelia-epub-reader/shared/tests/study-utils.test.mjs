import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { convertChineseText, applyChineseConversionToRoot } from '../chinese-convert.mjs';
import { buildTypographyCss, normalizeTypographyState } from '../typography.mjs';
import {
  normalizeChapterHref,
  ANNOTATION_COLORS,
  ANNOTATION_STYLES,
  QUOTE_CARD_THEMES,
  STUDY_NAVIGATION_COOLDOWN_MS,
  computeFloatingPopoverPosition,
  getStudyNavigationSuppressUntil,
  renderQuoteCardToCanvas,
  setStudyInteractionActive,
  setStudyNavigationCooldown,
  shouldBlockReaderNavigation,
} from '../annotation-utils.mjs';

test('convertChineseText handles literary CJK and contextual phrases while preserving codepoint length', () => {
  const simplified = '清晨我发现她梳理着长发，在台湾的窗台边翻开旧日历与笔记，觉得世界安静极了。';
  const traditional = convertChineseText(simplified, 'to_traditional');

  assert.equal(Array.from(traditional).length, Array.from(simplified).length);
  assert.ok(traditional.includes('發現'));
  assert.ok(traditional.includes('長髮'));
  assert.ok(traditional.includes('台灣'));
  assert.ok(traditional.includes('窗台'));
  assert.ok(traditional.includes('日曆'));
  assert.ok(traditional.includes('筆記'));
  assert.ok(traditional.includes('覺得'));
  assert.ok(traditional.includes('安靜'));

  const backToSimplified = convertChineseText(traditional, 'to_simplified');
  assert.equal(backToSimplified, simplified);

  assert.equal(convertChineseText('皇后在以后回宫面圣', 'to_traditional'), '皇后在以後回宮面聖');
  assert.equal(convertChineseText('吃面条与面包', 'to_traditional'), '吃麵條與麵包');
  assert.equal(convertChineseText(simplified, 'none'), simplified);
});

test('applyChineseConversionToRoot converts text nodes reversibly and skips rt/code/chrome', () => {
  const nodes = [];
  const makeNode = (value, tagName = 'P', excluded = false) => {
    const parent = {
      closest(selector) {
        if (excluded) return this;
        return null;
      },
    };
    const node = { nodeValue: value, parentElement: parent };
    nodes.push(node);
    return node;
  };

  const pNode = makeNode('海风吹过书页');
  const rtNode = makeNode('うみ', 'RT', true);
  let idx = 0;
  const root = {
    ownerDocument: {
      createTreeWalker() {
        return {
          nextNode() {
            return idx < nodes.length ? nodes[idx++] : null;
          },
        };
      },
    },
  };

  applyChineseConversionToRoot(root, 'to_traditional');
  assert.equal(pNode.nodeValue, '海風吹過書頁');
  assert.equal(rtNode.nodeValue, 'うみ');

  idx = 0;
  applyChineseConversionToRoot(root, 'to_simplified');
  assert.equal(pNode.nodeValue, '海风吹过书页');

  idx = 0;
  applyChineseConversionToRoot(root, 'none');
  assert.equal(pNode.nodeValue, '海风吹过书页');

  // Regression guard: shortened/split DOM text node must not restore full pre-split text.
  pNode.nodeValue = '海风吹过';
  idx = 0;
  applyChineseConversionToRoot(root, 'none');
  assert.equal(pNode.nodeValue, '海风吹过');
});

test('typography helpers clamp values and emit scoped CSS', () => {
  const normalized = normalizeTypographyState({
    paragraphSpacingEm: 9,
    firstLineIndent: true,
    letterSpacingEm: 1,
    textAlign: 'justify',
    chineseConversion: 'to_traditional',
  });
  assert.equal(normalized.paragraphSpacingEm, 2);
  assert.equal(normalized.letterSpacingEm, 0.25);
  assert.equal(normalized.firstLineIndent, true);
  assert.equal(normalized.textAlign, 'justify');

  const css = buildTypographyCss(normalized, 'body');
  assert.ok(css.includes('margin-block-end: 2em'));
  assert.ok(css.includes('text-indent: 2em'));
  assert.ok(css.includes('letter-spacing: 0.25em'));
  assert.ok(css.includes('text-align: justify'));
});

test('annotation-utils normalizes Komga and TTU chapter hrefs consistently', () => {
  assert.equal(normalizeChapterHref('OEBPS/ch01.xhtml#frag'), 'OEBPS/ch01.xhtml');
  assert.equal(
    normalizeChapterHref('http://127.0.0.1:25600/api/v1/books/abc/resource/OEBPS/ch01.xhtml#frag'),
    'OEBPS/ch01.xhtml'
  );
  assert.equal(ANNOTATION_COLORS.length, 5);
  assert.deepEqual(ANNOTATION_STYLES, ['highlight', 'underline', 'wavy']);
  assert.deepEqual(QUOTE_CARD_THEMES, ['light', 'sepia', 'dark']);
});

test('renderQuoteCardToCanvas draws onto an existing canvas with accent color and zero base64 roundtrip', () => {
  const calls = [];
  const ctx = {
    font: '',
    fillStyle: '',
    strokeStyle: '',
    lineWidth: 1,
    textAlign: 'left',
    measureText: (txt) => ({ width: String(txt).length * 14 }),
    setTransform: (...args) => calls.push(['setTransform', ...args]),
    fillRect: (...args) => calls.push(['fillRect', ...args]),
    fillText: (txt, x, y) => calls.push(['fillText', txt, x, y]),
    beginPath: () => {},
    roundRect: () => {},
    rect: () => {},
    moveTo: () => {},
    lineTo: () => {},
    fill: () => calls.push(['fill', ctx.fillStyle]),
    stroke: () => {},
  };
  const canvas = { width: 0, height: 0, getContext: () => ctx };

  const dims = renderQuoteCardToCanvas(canvas, {
    quote: '沿着通往崖顶的石阶往上走，风声会先于海浪抵达耳边。',
    note: '很克制的开篇意象。',
    bookTitle: '雾港诗选',
    chapterTitle: '其二 石阶与风信旗',
    theme: 'sepia',
    accentColor: '#60a5fa',
  });

  assert.equal(dims.width, 720);
  assert.ok(dims.height >= 460);
  assert.equal(canvas.width, 1440);
  assert.equal(canvas.height, dims.height * 2);
  assert.ok(calls.some((entry) => entry[0] === 'fill' && entry[1] === '#60a5fa'));
  assert.ok(calls.some((entry) => entry[0] === 'fillText' && String(entry[1]).includes('很克制的开篇意象')));
  assert.ok(calls.some((entry) => entry[0] === 'fillText' && entry[1] === 'Komelia Reader'));
});

test('EPUB shells opt into overlays-content and note modal CSS honors IME bottom inset', () => {
  const testsDir = dirname(fileURLToPath(import.meta.url));
  const komgaHtml = readFileSync(resolve(testsDir, '../../komga-webui/komga.html'), 'utf8');
  const ttsuHtml = readFileSync(resolve(testsDir, '../../ttu-ebook-reader/ttsu.html'), 'utf8');
  const noteModalCss = readFileSync(resolve(testsDir, '../note-modal.css'), 'utf8');

  assert.match(komgaHtml, /interactive-widget=overlays-content/);
  assert.match(ttsuHtml, /interactive-widget=overlays-content/);
  assert.match(noteModalCss, /--komelia-ime-bottom/);
  assert.match(noteModalCss, /max-height:\s*min\(100%,\s*86dvh,\s*660px\)/);
  assert.match(noteModalCss, /\[data-komelia-ime-open="true"\]/);
  assert.match(noteModalCss, /\.komelia-mark-popover/);
});

test('shouldBlockReaderNavigation and study state helpers enforce overlay, selection, target, and cooldown guards', () => {
  assert.equal(shouldBlockReaderNavigation({}), false);
  assert.equal(shouldBlockReaderNavigation({ studyUiOpen: true }), true);
  assert.equal(shouldBlockReaderNavigation({ hasSelection: true }), true);
  assert.equal(shouldBlockReaderNavigation({ hadSelectionAtGestureStart: true }), true);
  assert.equal(shouldBlockReaderNavigation({ isStudyTarget: true }), true);
  assert.equal(shouldBlockReaderNavigation({ now: 1000, suppressUntil: 1200 }), true);
  assert.equal(shouldBlockReaderNavigation({ now: 1200, suppressUntil: 1200 }), false);

  const mockRoot = { dataset: {} };
  setStudyInteractionActive(true, mockRoot);
  assert.equal(mockRoot.dataset.komeliaStudyActive, 'true');
  setStudyInteractionActive(false, mockRoot);
  assert.equal(mockRoot.dataset.komeliaStudyActive, undefined);

  const until = setStudyNavigationCooldown(STUDY_NAVIGATION_COOLDOWN_MS, mockRoot, 5000);
  assert.equal(until, 5000 + STUDY_NAVIGATION_COOLDOWN_MS);
  assert.equal(getStudyNavigationSuppressUntil(mockRoot), until);
});

test('computeFloatingPopoverPosition clamps within viewport and safe insets', () => {
  const above = computeFloatingPopoverPosition({
    anchorRect: { left: 150, top: 300, right: 250, bottom: 324, width: 100, height: 24 },
    viewportWidth: 400,
    viewportHeight: 800,
    popoverWidth: 320,
    popoverHeight: 148,
    safeTop: 32,
    safeBottom: 24,
  });
  assert.equal(above.left, 40);
  assert.equal(above.top, 300 - 148 - 12);

  const flippedBelow = computeFloatingPopoverPosition({
    anchorRect: { left: 10, top: 48, right: 60, bottom: 72, width: 50, height: 24 },
    viewportWidth: 360,
    viewportHeight: 800,
    popoverWidth: 320,
    popoverHeight: 148,
    safeTop: 36,
    safeBottom: 24,
  });
  assert.equal(flippedBelow.left, 12);
  assert.equal(flippedBelow.top, 72 + 12);

  const clampedBottom = computeFloatingPopoverPosition({
    anchorRect: { left: 320, top: 760, right: 360, bottom: 790, width: 40, height: 30 },
    viewportWidth: 360,
    viewportHeight: 800,
    popoverWidth: 320,
    popoverHeight: 148,
    safeTop: 20,
    safeBottom: 24,
  });
  assert.equal(clampedBottom.left, 360 - 320 - 12);
  assert.ok(clampedBottom.top <= 800 - 24 - 148 - 12);
});

test('D2Reader patch guards touch swipes and keyboard turns during active study UI or text selection', () => {
  const testsDir = dirname(fileURLToPath(import.meta.url));
  const d2Patch = readFileSync(
    resolve(testsDir, '../../komga-webui/patches/@d-i-t-a+reader+2.4.0.patch'),
    'utf8',
  );

  assert.match(d2Patch, /wrapper\.scrollTop \+ wrapper\.clientHeight >= wrapper\.scrollHeight - 2/);
  assert.match(d2Patch, /getContentBytesLength/);
  assert.match(d2Patch, /_TouchEventHandler/);
  assert.match(d2Patch, /KeyboardEventHandler/);
  assert.match(d2Patch, /komeliaStudyActive/);
  assert.match(d2Patch, /komeliaStudySuppressUntil/);
  assert.doesNotMatch(d2Patch, /reader\.css\.map/);
});

test('chapter offsets distinguish TTU, Readium and older unrecognized IDs', async () => {
  const {chapterTextOffset, nearestQuoteIndex} = await import('../annotation-utils.mjs');
  const annotation = {
    id: 'book:c.xhtml:12:18:123', bookId: 'book', chapterReference: 'c.xhtml',
    createdAt: 123, startCharacter: 1012, endCharacter: 1018,
  };
  assert.equal(chapterTextOffset(annotation), 12);
  assert.equal(chapterTextOffset({...annotation, id: 'other', locatorJson: '{"komeliaChapterOffset":12}'}), 12);
  assert.equal(chapterTextOffset({...annotation, id: 'other', startCharacter: 12, locatorJson: '{"locations":{}}'}, 1000), 12);
  assert.equal(chapterTextOffset({...annotation, id: 'book:c.xhtml:8:9:123'}, 1000), 12);
  assert.equal(nearestQuoteIndex('Marker one.  Marker two.', 'Marker', 12), 13);
  assert.equal(nearestQuoteIndex('Marker one.  Marker two.', 'Marker', 2), 0);
  assert.equal(nearestQuoteIndex('Marker one.  Marker two.', 'other', 3), -1);
});
