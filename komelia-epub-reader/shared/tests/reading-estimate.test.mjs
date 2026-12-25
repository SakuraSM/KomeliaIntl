import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AdaptiveSpeedTracker,
  DEFAULT_CJK_CHARS_PER_MIN,
  DEFAULT_LATIN_WORDS_PER_MIN,
  countReadableUnits,
  estimateChapterRemainingMinutes,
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
  assert.equal(latin.totalEffectiveUnits, 7 * (DEFAULT_CJK_CHARS_PER_MIN / DEFAULT_LATIN_WORDS_PER_MIN));

  const mixed = countReadableUnits('在 2026 年阅读 Komelia client 文档');
  assert.equal(mixed.cjkChars, 6);
  assert.equal(mixed.latinWords, 3); // 2026, Komelia, client
  assert.equal(mixed.totalEffectiveUnits, 6 + 3 * 1.5);
});

test('estimateChapterRemainingMinutes supports CJK and English cold starts and guards invalid/unreliable states', () => {
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: 0 }), 2);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: 300 }), 1);
  assert.equal(estimateChapterRemainingMinutes({ totalUnits: 600, readUnits: 600 }), 0);

  const english400 = countReadableUnits(Array.from({ length: 400 }, (_, i) => `word${i}`).join(' '));
  assert.equal(
    estimateChapterRemainingMinutes({ totalUnits: english400.totalEffectiveUnits, readUnits: 0 }),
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

test('AdaptiveSpeedTracker updates smoothly on steady reading and ignores jumps/idle/backtracks', () => {
  const tracker = new AdaptiveSpeedTracker();
  assert.equal(tracker.getUnitsPerMinute(), 300);

  tracker.observeProgress({ chapterKey: 'ch1', readUnits: 0, nowMs: 0 });
  // Steady 600 units/min -> 300 units in 30 seconds -> EWMA blends toward 600
  const afterSteady = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 300, nowMs: 30_000 });
  assert.equal(Math.round(afterSteady), 390);

  // Backtrack must not corrupt estimate
  const afterBack = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 150, nowMs: 35_000 });
  assert.equal(afterBack, afterSteady);

  // Sudden large jump (> maxJumpUnits) must be ignored
  const afterJump = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 4500, nowMs: 45_000 });
  assert.equal(afterJump, afterSteady);

  // Idle gap (> 3 min) must be ignored
  const afterIdle = tracker.observeProgress({ chapterKey: 'ch1', readUnits: 4700, nowMs: 300_000 });
  assert.equal(afterIdle, afterSteady);

  // Chapter switch resets baseline without altering speed
  const afterSwitch = tracker.observeProgress({ chapterKey: 'ch2', readUnits: 0, nowMs: 305_000 });
  assert.equal(afterSwitch, afterSteady);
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
