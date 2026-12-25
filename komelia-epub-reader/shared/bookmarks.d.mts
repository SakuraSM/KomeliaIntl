export const PULL_BOOKMARK_BAND_HEIGHT_PX: number;
export const PULL_BOOKMARK_MIN_TOP_PX: number;
export const PULL_BOOKMARK_THRESHOLD_PX: number;
export const PULL_BOOKMARK_AXIS_RATIO: number;

export interface BookmarkLocationLike {
  chapterHref: string;
  progression?: number | null;
  characterOffset?: number | null;
  deletedAt?: number | null;
}

export interface PullDownBookmarkState {
  active: boolean;
  deltaY: number;
  progress: number;
  armed: boolean;
}

export interface PullDownBookmarkRecognizer {
  onStart(input?: {
    x?: number;
    y?: number;
    safeTop?: number;
    touchCount?: number;
    scrollTop?: number;
    zoomScale?: number;
    blocked?: boolean;
  }): PullDownBookmarkState;
  onMove(input?: {
    x?: number;
    y?: number;
    blocked?: boolean;
  }): PullDownBookmarkState;
  onEnd(): { triggered: boolean };
  onCancel(): PullDownBookmarkState;
  getState(): PullDownBookmarkState;
}

export function matchesBookmarkLocation(
  existing: BookmarkLocationLike | null | undefined,
  current: BookmarkLocationLike | null | undefined,
): boolean;

export function findMatchingBookmark<T extends BookmarkLocationLike>(
  bookmarks: readonly T[] | null | undefined,
  current: BookmarkLocationLike | null | undefined,
): T | null;

export function extractReadableExcerpt(text: string, maxChars?: number): string;

export function createPullDownBookmarkRecognizer(options?: {
  bandHeightPx?: number;
  minTopPx?: number;
  thresholdPx?: number;
  axisRatio?: number;
}): PullDownBookmarkRecognizer;

export function resolveBookmarkTargetCharacter(
  bm: BookmarkLocationLike & {engine?: string},
  sections: readonly {reference: string; startCharacter?: number; characters?: number}[] | null | undefined,
  bookCharCount: number,
): number | null;
