export const DEFAULT_CJK_CHARS_PER_MIN: number;
export const DEFAULT_LATIN_WORDS_PER_MIN: number;
export const CJK_TO_LATIN_WORD_RATIO: number;
export const DEFAULT_SPEED_STORAGE_KEY: string;

export interface ReadableUnitCounts {
  cjkChars: number;
  latinWords: number;
  totalEffectiveUnits: number;
}

export interface SpeedStorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
}

export interface AdaptiveSpeedTrackerOptions {
  coldStartUnitsPerMin?: number;
  minUnitsPerMin?: number;
  maxUnitsPerMin?: number;
  minSampleMs?: number;
  maxSampleMs?: number;
  minSampleUnits?: number;
  maxJumpUnits?: number;
  alpha?: number;
  coldStartAlpha?: number;
  windowSize?: number;
  storageKey?: string | null;
  storage?: SpeedStorageLike | null;
  nowMs?: number;
}

export class AdaptiveSpeedTracker {
  constructor(options?: AdaptiveSpeedTrackerOptions);
  pause(nowMs?: number): void;
  resume(nowMs?: number): void;
  resetBaseline(): void;
  observeProgress(input: { chapterKey: string; readUnits: number; nowMs: number }): number;
  getUnitsPerMinute(): number;
}

export function extractReadableText(root: Element | null | undefined): string;

export function countReadableUnits(text: string): ReadableUnitCounts;

export function estimateChapterRemainingMinutes(input: {
  totalUnits: number;
  readUnits: number;
  unitsPerMin?: number;
  reliable?: boolean;
  previousMinutes?: number | null;
  hysteresisMinutes?: number;
}): number | null;

export function formatChapterRemainingLabel(minutes: number | null | undefined, locale?: string): string;
