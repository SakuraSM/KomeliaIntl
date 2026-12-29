export const DEFAULT_CJK_CHARS_PER_MIN = 420;
export const DEFAULT_LATIN_WORDS_PER_MIN = 230;
export const CJK_TO_LATIN_WORD_RATIO = DEFAULT_CJK_CHARS_PER_MIN / DEFAULT_LATIN_WORDS_PER_MIN;
export const DEFAULT_SPEED_STORAGE_KEY = 'komelia:reading-speed-v1';

const CJK_CHAR_RE = /\p{Script=Han}|\p{Script=Hiragana}|\p{Script=Katakana}|\p{Script=Hangul}/gu;
const LATIN_WORD_RE = /[\p{L}\p{N}]+(?:['’\-][\p{L}\p{N}]+)*/gu;
const INVISIBLE_RE = /[\u200B-\u200D\uFEFF]/g;
const IGNORED_TEXT_SELECTOR = 'script, style, noscript, template, rt, rp, svg, [hidden], [aria-hidden="true"]';
const SPEED_STORAGE_MAX_AGE_MS = 90 * 24 * 60 * 60 * 1000;

/**
 * Extracts visible, readable text from a DOM container while skipping ruby annotations
 * (<rt>/<rp>), scripts, styles, SVGs, and explicitly hidden elements.
 */
export function extractReadableText(root) {
  if (!root) {
    return '';
  }
  const doc = root.ownerDocument;
  if (doc && typeof doc.createTreeWalker === 'function') {
    const walker = doc.createTreeWalker(root, 4 /* NodeFilter.SHOW_TEXT */);
    const chunks = [];
    let current = walker.nextNode();
    while (current) {
      const value = current.nodeValue;
      if (value && value.trim()) {
        const parent = current.parentElement;
        if (!parent || typeof parent.closest !== 'function' || !parent.closest(IGNORED_TEXT_SELECTOR)) {
          chunks.push(value);
        }
      }
      current = walker.nextNode();
    }
    return chunks.join(' ');
  }
  if (typeof root.innerText === 'string' && root.innerText.trim()) {
    return root.innerText;
  }
  return typeof root.textContent === 'string' ? root.textContent : '';
}

/**
 * Counts CJK characters and non-CJK words, normalized to CJK-equivalent readable units
 * (where DEFAULT_LATIN_WORDS_PER_MIN words/min == DEFAULT_CJK_CHARS_PER_MIN CJK chars/min).
 */
export function countReadableUnits(text) {
  if (typeof text !== 'string' || !text.trim()) {
    return { cjkChars: 0, latinWords: 0, totalEffectiveUnits: 0 };
  }
  const cleaned = text.replace(INVISIBLE_RE, '');
  const cjkMatches = cleaned.match(CJK_CHAR_RE);
  const cjkChars = cjkMatches ? cjkMatches.length : 0;

  const withoutCjk = cleaned.replace(CJK_CHAR_RE, ' ');
  const wordMatches = withoutCjk.match(LATIN_WORD_RE);
  const latinWords = wordMatches ? wordMatches.length : 0;

  return {
    cjkChars,
    latinWords,
    totalEffectiveUnits: cjkChars + latinWords * CJK_TO_LATIN_WORD_RATIO,
  };
}

function medianOf(values) {
  if (!values.length) {
    return 0;
  }
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  if (sorted.length % 2 === 1) {
    return sorted[mid];
  }
  return (sorted[mid - 1] + sorted[mid]) / 2;
}

function resolveStorage(customStorage) {
  if (customStorage) {
    return customStorage;
  }
  try {
    if (typeof globalThis !== 'undefined' && globalThis.localStorage) {
      return globalThis.localStorage;
    }
  } catch {
    // Sandboxed WebViews can throw when probing localStorage.
  }
  return null;
}

export class AdaptiveSpeedTracker {
  constructor(options = {}) {
    this.coldStartUnitsPerMin = options.coldStartUnitsPerMin ?? DEFAULT_CJK_CHARS_PER_MIN;
    this.minUnitsPerMin = options.minUnitsPerMin ?? 100;
    this.maxUnitsPerMin = options.maxUnitsPerMin ?? 1400;
    this.minSampleMs = options.minSampleMs ?? 4000;
    this.maxSampleMs = options.maxSampleMs ?? 90000;
    this.minSampleUnits = options.minSampleUnits ?? 60;
    this.maxJumpUnits = options.maxJumpUnits ?? 2500;
    this.alpha = options.alpha ?? 0.25;
    this.coldStartAlpha = options.coldStartAlpha ?? 0.45;
    this.windowSize = Math.max(1, options.windowSize ?? 8);
    this.storageKey = options.storageKey ?? null;
    this.storage = this.storageKey ? resolveStorage(options.storage) : null;

    this.unitsPerMin = this.coldStartUnitsPerMin;
    this.lastChapterKey = null;
    this.lastReadUnits = 0;
    this.lastTimestampMs = null;
    this.pausedAtMs = null;
    this.accumulatedPausedMs = 0;
    this.sampleCount = 0;
    this.recentRates = [];

    this.#restorePersistedSpeed(options.nowMs ?? Date.now());
  }

  pause(nowMs = Date.now()) {
    if (!Number.isFinite(nowMs) || this.pausedAtMs !== null) {
      return;
    }
    this.pausedAtMs = nowMs;
  }

  resume(nowMs = Date.now()) {
    if (!Number.isFinite(nowMs) || this.pausedAtMs === null) {
      return;
    }
    const pausedDuration = Math.max(0, nowMs - this.pausedAtMs);
    this.accumulatedPausedMs += pausedDuration;
    this.pausedAtMs = null;
  }

  resetBaseline() {
    this.lastChapterKey = null;
    this.lastReadUnits = 0;
    this.lastTimestampMs = null;
    this.accumulatedPausedMs = 0;
  }

  observeProgress({ chapterKey, readUnits, nowMs }) {
    if (
      typeof chapterKey !== 'string' ||
      !chapterKey ||
      !Number.isFinite(readUnits) ||
      readUnits < 0 ||
      !Number.isFinite(nowMs)
    ) {
      return this.unitsPerMin;
    }

    if (this.pausedAtMs !== null) {
      // Do not sample while hidden or interacting with overlays; re-anchor pause start too
      // so resume() does not subtract time from before this re-anchored baseline.
      this.lastChapterKey = chapterKey;
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      this.pausedAtMs = nowMs;
      this.accumulatedPausedMs = 0;
      return this.unitsPerMin;
    }

    if (this.lastChapterKey !== chapterKey || this.lastTimestampMs === null) {
      this.lastChapterKey = chapterKey;
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      this.accumulatedPausedMs = 0;
      return this.unitsPerMin;
    }

    const deltaUnits = readUnits - this.lastReadUnits;
    const rawDeltaMs = nowMs - this.lastTimestampMs;
    const effectiveDeltaMs = rawDeltaMs - this.accumulatedPausedMs;

    if (deltaUnits < 0 || rawDeltaMs < 0) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      this.accumulatedPausedMs = 0;
      return this.unitsPerMin;
    }

    if (deltaUnits === 0) {
      if (effectiveDeltaMs > this.maxSampleMs) {
        this.lastTimestampMs = nowMs;
        this.accumulatedPausedMs = 0;
      }
      return this.unitsPerMin;
    }

    if (deltaUnits > this.maxJumpUnits || effectiveDeltaMs > this.maxSampleMs) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      this.accumulatedPausedMs = 0;
      return this.unitsPerMin;
    }

    if (effectiveDeltaMs < this.minSampleMs || deltaUnits < this.minSampleUnits) {
      return this.unitsPerMin;
    }

    const observedRate = deltaUnits / (effectiveDeltaMs / 60000);
    if (observedRate < this.minUnitsPerMin * 0.5 || observedRate > this.maxUnitsPerMin * 2) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      this.accumulatedPausedMs = 0;
      return this.unitsPerMin;
    }

    const clampedRate = Math.min(this.maxUnitsPerMin, Math.max(this.minUnitsPerMin, observedRate));
    this.recentRates.push(clampedRate);
    if (this.recentRates.length > this.windowSize) {
      this.recentRates.shift();
    }

    const robustRate = medianOf(this.recentRates);
    const weight = this.sampleCount < 3 ? this.coldStartAlpha : this.alpha;
    this.unitsPerMin = this.unitsPerMin * (1 - weight) + robustRate * weight;
    this.sampleCount += 1;
    this.lastReadUnits = readUnits;
    this.lastTimestampMs = nowMs;
    this.accumulatedPausedMs = 0;
    this.#persistSpeed(nowMs);
    return this.unitsPerMin;
  }

  getUnitsPerMinute() {
    return this.unitsPerMin;
  }

  #restorePersistedSpeed(nowMs) {
    if (!this.storage || !this.storageKey) {
      return;
    }
    try {
      const raw = this.storage.getItem(this.storageKey);
      if (!raw) {
        return;
      }
      const parsed = JSON.parse(raw);
      const savedRate = Number(parsed?.unitsPerMin);
      const savedSamples = Number(parsed?.sampleCount);
      const updatedAt = Number(parsed?.updatedAt);
      if (
        !Number.isFinite(savedRate) ||
        savedRate < this.minUnitsPerMin ||
        savedRate > this.maxUnitsPerMin
      ) {
        return;
      }
      if (Number.isFinite(updatedAt) && nowMs - updatedAt > SPEED_STORAGE_MAX_AGE_MS) {
        return;
      }
      this.unitsPerMin = savedRate;
      if (Number.isFinite(savedSamples) && savedSamples > 0) {
        this.sampleCount = Math.min(100, Math.floor(savedSamples));
      }
      this.recentRates = [savedRate];
    } catch {
      // Ignore malformed storage entries.
    }
  }

  #persistSpeed(nowMs) {
    if (!this.storage || !this.storageKey) {
      return;
    }
    try {
      this.storage.setItem(
        this.storageKey,
        JSON.stringify({
          unitsPerMin: Math.round(this.unitsPerMin * 10) / 10,
          sampleCount: this.sampleCount,
          updatedAt: nowMs,
        }),
      );
    } catch {
      // Ignore quota or privacy-mode storage errors.
    }
  }
}

export function estimateChapterRemainingMinutes({
  totalUnits,
  readUnits,
  unitsPerMin = DEFAULT_CJK_CHARS_PER_MIN,
  reliable = true,
  previousMinutes = null,
  hysteresisMinutes = 0.18,
}) {
  if (
    !reliable ||
    !Number.isFinite(totalUnits) ||
    totalUnits <= 0 ||
    !Number.isFinite(readUnits) ||
    readUnits < 0 ||
    !Number.isFinite(unitsPerMin) ||
    unitsPerMin <= 0
  ) {
    return null;
  }
  const remainingUnits = totalUnits - readUnits;
  if (remainingUnits <= 0) {
    return 0;
  }
  const rawMinutes = remainingUnits / unitsPerMin;
  if (rawMinutes < 0.5) {
    return 0;
  }
  const rounded = Math.max(1, Math.round(rawMinutes));
  if (
    typeof previousMinutes === 'number' &&
    Number.isFinite(previousMinutes) &&
    previousMinutes >= 1 &&
    Math.abs(rawMinutes - previousMinutes) < 0.5 + Math.max(0, hysteresisMinutes)
  ) {
    return previousMinutes;
  }
  return rounded;
}

export function formatChapterRemainingLabel(minutes, locale = 'en') {
  if (minutes === null || minutes === undefined || !Number.isFinite(minutes)) {
    return '--';
  }
  const isZh = typeof locale === 'string' && locale.toLowerCase().startsWith('zh');
  const rounded = Math.round(minutes);
  if (rounded <= 0) {
    return isZh ? '本章将完' : '<1 min';
  }
  if (rounded < 60) {
    return isZh ? `约 ${rounded} 分钟` : `~${rounded} min`;
  }
  const hours = Math.floor(rounded / 60);
  const mins = rounded % 60;
  if (isZh) {
    return mins > 0 ? `约 ${hours} 小时 ${mins} 分钟` : `约 ${hours} 小时`;
  }
  return mins > 0 ? `~${hours}h ${mins}m` : `~${hours}h`;
}
