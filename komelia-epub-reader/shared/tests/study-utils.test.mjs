import test from 'node:test';
import assert from 'node:assert/strict';
import { convertChineseText, applyChineseConversionToRoot } from '../chinese-convert.mjs';
import { buildTypographyCss, normalizeTypographyState } from '../typography.mjs';
import { normalizeChapterHref, ANNOTATION_COLORS, ANNOTATION_STYLES } from '../annotation-utils.mjs';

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
});
