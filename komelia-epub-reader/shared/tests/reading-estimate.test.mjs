import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AdaptiveSpeedTracker,
  CJK_TO_LATIN_WORD_RATIO,
  DEFAULT_CJK_CHARS_PER_MIN,
  DEFAULT_LATIN_WORDS_PER_MIN,
  countReadableUnits,
  estimateChapterRemainingMinutes,
  extractReadableText,
  formatChapterRemainingLabel,
} from '../reading-estimate.mjs';

test('countReadableUnits handles CJK, English, and mixed text consistently', () => {
  const cjk = countReadableUnits('清晨海面上亮起航标灯，风从码头吹来。');
  assert.equal(cjk.cjkChars, 16);
  assert.equal(cjk.latinWords, 0);
  assert.equal(cjk.totalEffectiveUnits, 16);

  const latin = countReadableUnits('Hello brave new world across the sea.');
  assert.equal(latin.cjkChars, 0);
  assert.equal(latin.latinWords, 7);
  assert.equal(latin.totalEffectiveUnits, 7 * CJK_TO_LATIN_WORD_RATIO);

  const mixed = countReadableUnits('在 2026 年阅读 Komelia client 文档');
  assert.equal(mixed.cjkChars, 6);
  assert.equal(mixed.latinWords, 3); // 2026, Komelia, client
  assert.equal(mixed.totalEffectiveUnits, 6 + 3 * CJK_TO_LATIN_WORD_RATIO);
});

test('extractReadableText excludes ruby annotations, scripts, styles, and hidden elements', () => {
  const nodes = [
    { nodeValue: '漢字', parentElement: { closest: (sel) => sel.includes('rt') ? null : null } },
    { nodeValue: 'かんじ', parentElement: { closest: (sel) => sel.includes('rt') ? {} : null } },
    { nodeValue: '.css { color: red; }', parentElement: { closest: (sel) => sel.includes('style') ? {} : null } },
    { nodeValue: 'Hidden note', parentElement: { closest: (sel) => sel.includes('aria-hidden') ? {} : null } },
    { nodeValue: '正文内容', parentElement: { closest: () => null } },
  ];
  let idx = 0;
  const fakeRoot = {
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
  const extracted = extractReadableText(fakeRoot);
  assert.equal(extracted, '漢字 正文内容');
  assert.equal(countReadableUnits(extracted).cjkChars, 6);
});

test('estimateChapterRemainingMinutes rounds fairly, signals near-end under 30s, and applies hysteresis', () => {
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: DEFAULT_CJK_CHARS_PER_MIN * 2, readUnits: 0 }), 2);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: DEFAULT_CJK_CHARS_PER_MIN * 2, readUnits: DEFAULT_CJK_CHARS_PER_MIN }), 1);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: DEFAULT_CJK_CHARS_PER_MIN * 2, readUnits: DEFAULT_CJK_CHARS_PER_MIN * 2 }), 0);

  // Under 0.5 min remaining -> 0 ("本章将完" / "<1 min") rather than always rounding up to 1
  assert.equal(
    estimateChapterRemainingMinutes({ totalUnits: 1000, readUnits: 850, unitsPerMin: 400 }),
    0,
  );
  // 1.1 min remaining rounds to 1 (no longer overestimated as 2)
  assert.equal(
    estimateChapterRemainingMinutes({ totalUnits: 440, readUnits: 0, unitsPerMin: 400 }),
    1,
  );

  // Hysteresis keeps previousMinutes when hovering just across a .5 boundary
  assert.equal(
    estimateChapterRemainingMinutes({
      totalUnits: 1020,
      readUnits: 0,
      unitsPerMin: 400, // 2.55 min
      previousMinutes: 2,
    }),
    2,
  );
  // Moves to 3 once clearly above 2.68 min
  assert.equal(
    estimateChapterRemainingMinutes({
      totalUnits: 1120,
      readUnits: 0,
      unitsPerMin: 400, // 2.80 min
      previousMinutes: 2,
    }),
    3,
  );

  const english2Min = countReadableUnits(
    Array.from({ length: DEFAULT_LATIN_WORDS_PER_MIN * 2 }, (_, i) => `word${i}`).join(' '),
  );
  assert.equal(
    estimateChapterRemainingMinutes({ totalUnits: english2Min.totalEffectiveUnits, readUnits: 0 }),
    2,
  );

  assert.equal(
    estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: 100, reliable: false }),
    null,
  );
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 0, readUnits: 0 }), null);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: -1 }), null);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: 0, unitsPerMin: 0 }), null);
});

test('AdaptiveSpeedTracker converges quickly, resists outliers/micro-scrolls, excludes paused time, and persists speed', () => {
  const store = new Map();
  const mockStorage = {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => { store.set(k, v); },
  };

  const tracker = new AdaptiveSpeedTracker({
    storageKey: 'test-speed',
    storage: mockStorage,
    nowMs: 1_000_000,
  });
  assert.equal(tracker.getUnitsPerMinute(), DEFAULT_CJK_CHARS_PER_MIN);

  tracker.observeProgress({ chapterKey: 'ch1', readUnits: 0, nowMs: 1_000_000 });

  // Tiny scroll (< minSampleUnits) must not inject a slow garbage sample
  const afterTinyScroll = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 20, nowMs: 1_010_000 });
  assert.equal(afterTinyScroll, DEFAULT_CJK_CHARS_PER_MIN);

  // User reads 300 units in 30s (600 u/min) with a 20s pause in the middle (50s wall time, 30s active)
  tracker.observeProgress({ chapterKey: 'ch1', readUnits: 0, nowMs: 2_000_000 });
  tracker.pause(2_010_000);
  tracker.resume(2_030_000);
  const afterPausedRead = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 300, nowMs: 2_050_000 });
  // Cold start converges rapidly (420 * 0.55 + 600 * 0.45 = 501)
  assert.equal(Math.round(afterPausedRead), 501);

  // Another steady 600 u/min sample moves closer to 600
  const afterSecondSteady = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 600, nowMs: 2_080_000 });
  assert.ok(afterSecondSteady > 540 && afterSecondSteady < 560);

  // Backtrack, huge jump, and >90s idle must not corrupt estimate
  assert.equal(tracker.observeProgress({ chapterKey: 'ch1', readUnits: 300, nowMs: 2_090_000 }), afterSecondSteady);
  assert.equal(tracker.observeProgress({ chapterKey: 'ch1', readUnits: 4500, nowMs: 2_100_000 }), afterSecondSteady);
  assert.equal(tracker.observeProgress({ chapterKey: 'ch1', readUnits: 4700, nowMs: 2_250_000 }), afterSecondSteady);

  // Single slow outlier is cushioned by the sliding median window
  tracker.observeProgress({ chapterKey: 'ch1', readUnits: 5000, nowMs: 2_260_000 });
  const afterOutlier = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 5100, nowMs: 2_320_000 }); // 100 u/min
  assert.ok(afterOutlier > 540, `Expected median window to resist single slow outlier, got ${afterOutlier}`);

  // New tracker instance restores persisted speed across book switches / app restarts
  const restored = new AdaptiveSpeedTracker({
    storageKey: 'test-speed',
    storage: mockStorage,
    nowMs: 2_500_000,
  });
  assert.ok(Math.abs(restored.getUnitsPerMinute() - afterOutlier) < 0.2);

  // Expired storage (> 90 days) falls back to cold start
  const expired = new AdaptiveSpeedTracker({
    storageKey: 'test-speed',
    storage: mockStorage,
    nowMs: 2_500_000 + 91 * 24 * 60 * 60 * 1000,
  });
  assert.equal(expired.getUnitsPerMinute(), DEFAULT_CJK_CHARS_PER_MIN);
});

test('AdaptiveSpeedTracker re-anchors pausedAtMs when progress moves while paused', () => {
  const tracker = new AdaptiveSpeedTracker();
  tracker.observeProgress({ chapterKey: 'ch1', readUnits: 0, nowMs: 0 });
  tracker.pause(10_000);
  // Navigation while paused (e.g., jumping via TOC) re-anchors both baseline and pause start.
  tracker.observeProgress({ chapterKey: 'ch2', readUnits: 0, nowMs: 30_000 });
  tracker.resume(35_000);
  // Read 200 units in 20s active time (35_000 -> 55_000) => 600 units/min, not inflated by pre-jump pause.
  const rate = tracker.observeProgress({ chapterKey: 'ch2', readUnits: 200, nowMs: 55_000 });
  assert.equal(Math.round(rate), Math.round(DEFAULT_CJK_CHARS_PER_MIN * 0.55 + 600 * 0.45));
});

test('formatChapterRemainingLabel localizes en and zh-CN and returns -- for unavailable', () => {
  assert.equal(formatChapterRemainingLabel(null, 'zh-CN'), '--');
  assert.equal(formatChapterRemainingLabel(undefined, 'en'), '--');
  assert.equal(formatChapterRemainingLabel(0, 'en'), '<1 min');
  assert.equal(formatChapterRemainingLabel(0, 'zh-CN'), '本章将完');
  assert.equal(formatChapterRemainingLabel(12, 'en'), '~12 min');
  assert.equal(formatChapterRemainingLabel(12, 'zh-CN'), '约 12 分钟');
  assert.equal(formatChapterRemainingLabel(75, 'en'), '~1h 15m');
  assert.equal(formatChapterRemainingLabel(75, 'zh-CN'), '约 1 小时 15 分钟');
  assert.equal(formatChapterRemainingLabel(120, 'zh-CN'), '约 2 小时');
});
