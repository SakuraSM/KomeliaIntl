export const DEFAULT_CJK_CHARS_PER_MIN: number;
export const DEFAULT_LATIN_WORDS_PER_MIN: number;
export const CJK_TO_LATIN_WORD_RATIO: number;

export interface ReadableUnitCounts {
  cjkChars: number;
  latinWords: number;
  totalEffectiveUnits: number;
}

export interface AdaptiveSpeedTrackerOptions {
  coldStartUnitsPerMin?: number;
  minUnitsPerMin?: number;
  maxUnitsPerMin?: number;
  minSampleMs?: number;
  maxSampleMs?: number;
  maxJumpUnits?: number;
  alpha?: number;
}

export class AdaptiveSpeedTracker {
  constructor(options?: AdaptiveSpeedTrackerOptions);
  observeProgress(input: { chapterKey: string; readUnits: number; nowMs: number }): number;
  getUnitsPerMinute(): number;
}

export function countReadableUnits(text: string): ReadableUnitCounts;

export function estimateChapterRemainingMinutes(input: {
  totalUnits: number;
  readUnits: number;
  unitsPerMin?: number;
  reliable?: boolean;
}): number | null;

export function formatChapterRemainingLabel(minutes: number | null | undefined, locale?: string): string;
