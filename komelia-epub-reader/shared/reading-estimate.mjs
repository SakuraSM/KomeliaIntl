export const DEFAULT_CJK_CHARS_PER_MIN = 300;
export const DEFAULT_LATIN_WORDS_PER_MIN = 200;
export const CJK_TO_LATIN_WORD_RATIO = DEFAULT_CJK_CHARS_PER_MIN / DEFAULT_LATIN_WORDS_PER_MIN;

const CJK_CHAR_RE = /\p{Script=Han}|\p{Script=Hiragana}|\p{Script=Katakana}|\p{Script=Hangul}/gu;
const LATIN_WORD_RE = /[\p{L}\p{N}]+(?:['’\-][\p{L}\p{N}]+)*/gu;
const INVISIBLE_RE = /[\u200B-\u200D\uFEFF]/g;

/**
 * Counts CJK characters and non-CJK words, normalized to CJK-equivalent readable units
 * (where 200 English words/min == 300 CJK chars/min -> 1 word = 1.5 effective units).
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

export class AdaptiveSpeedTracker {
  constructor(options = {}) {
    this.coldStartUnitsPerMin = options.coldStartUnitsPerMin ?? DEFAULT_CJK_CHARS_PER_MIN;
    this.minUnitsPerMin = options.minUnitsPerMin ?? 80;
    this.maxUnitsPerMin = options.maxUnitsPerMin ?? 1200;
    this.minSampleMs = options.minSampleMs ?? 4000;
    this.maxSampleMs = options.maxSampleMs ?? 180000;
    this.maxJumpUnits = options.maxJumpUnits ?? 2500;
    this.alpha = options.alpha ?? 0.3;

    this.unitsPerMin = this.coldStartUnitsPerMin;
    this.lastChapterKey = null;
    this.lastReadUnits = 0;
    this.lastTimestampMs = null;
    this.sampleCount = 0;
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

    if (this.lastChapterKey !== chapterKey || this.lastTimestampMs === null) {
      this.lastChapterKey = chapterKey;
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      return this.unitsPerMin;
    }

    const deltaUnits = readUnits - this.lastReadUnits;
    const deltaMs = nowMs - this.lastTimestampMs;

    if (deltaUnits <= 0 || deltaMs < 0) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      return this.unitsPerMin;
    }

    if (deltaUnits > this.maxJumpUnits || deltaMs > this.maxSampleMs) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      return this.unitsPerMin;
    }

    if (deltaMs < this.minSampleMs) {
      return this.unitsPerMin;
    }

    const observedRate = deltaUnits / (deltaMs / 60000);
    if (observedRate < this.minUnitsPerMin * 0.5 || observedRate > this.maxUnitsPerMin * 2) {
      this.lastReadUnits = readUnits;
      this.lastTimestampMs = nowMs;
      return this.unitsPerMin;
    }

    const clampedRate = Math.min(this.maxUnitsPerMin, Math.max(this.minUnitsPerMin, observedRate));
    this.unitsPerMin = this.unitsPerMin * (1 - this.alpha) + clampedRate * this.alpha;
    this.sampleCount += 1;
    this.lastReadUnits = readUnits;
    this.lastTimestampMs = nowMs;
    return this.unitsPerMin;
  }

  getUnitsPerMinute() {
    return this.unitsPerMin;
  }
}

export function estimateChapterRemainingMinutes({
  totalUnits,
  readUnits,
  unitsPerMin = DEFAULT_CJK_CHARS_PER_MIN,
  reliable = true,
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
  if (readUnits >= totalUnits) {
    return 0;
  }
  return Math.max(1, Math.ceil((totalUnits - readUnits) / unitsPerMin));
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
