import { normalizeChapterHref } from './annotation-utils.mjs';

export const PULL_BOOKMARK_BAND_HEIGHT_PX = 48;
export const PULL_BOOKMARK_MIN_TOP_PX = 12;
export const PULL_BOOKMARK_THRESHOLD_PX = 64;
export const PULL_BOOKMARK_AXIS_RATIO = 1.5;

export function matchesBookmarkLocation(existing, current) {
  if (!existing || !current || existing.deletedAt != null) return false;
  const existingHref = normalizeChapterHref(existing.chapterHref || '');
  const targetHref = normalizeChapterHref(current.chapterHref || '');
  if (!existingHref || existingHref !== targetHref) return false;

  const existingProg = existing.progression;
  const targetProg = current.progression;
  if (
    typeof existingProg === 'number' &&
    Number.isFinite(existingProg) &&
    typeof targetProg === 'number' &&
    Number.isFinite(targetProg)
  ) {
    return Math.abs(existingProg - targetProg) <= 0.015;
  }

  const existingOffset = Number(existing.characterOffset ?? 0);
  const targetOffset = Number(current.characterOffset ?? 0);
  if (
    (Number.isFinite(existingOffset) && existingOffset > 0) ||
    (Number.isFinite(targetOffset) && targetOffset > 0)
  ) {
    return Math.abs(existingOffset - targetOffset) <= 80;
  }

  return true;
}

export function findMatchingBookmark(bookmarks, current) {
  if (!Array.isArray(bookmarks) || !current) return null;
  return bookmarks.find((bm) => matchesBookmarkLocation(bm, current)) ?? null;
}

export function extractReadableExcerpt(text, maxChars = 64) {
  if (typeof text !== 'string') return '';
  const collapsed = text.replace(/\s+/g, ' ').trim();
  if (!collapsed) return '';
  const chars = Array.from(collapsed);
  if (chars.length <= maxChars) return collapsed;
  return `${chars.slice(0, maxChars).join('')}…`;
}

export function createPullDownBookmarkRecognizer(options = {}) {
  const bandHeightPx = options.bandHeightPx ?? PULL_BOOKMARK_BAND_HEIGHT_PX;
  const minTopPx = options.minTopPx ?? PULL_BOOKMARK_MIN_TOP_PX;
  const thresholdPx = options.thresholdPx ?? PULL_BOOKMARK_THRESHOLD_PX;
  const axisRatio = options.axisRatio ?? PULL_BOOKMARK_AXIS_RATIO;

  let active = false;
  let startX = 0;
  let startY = 0;
  let deltaY = 0;
  let progress = 0;
  let armed = false;

  function getState() {
    return { active, deltaY, progress, armed };
  }

  function reset() {
    active = false;
    startX = 0;
    startY = 0;
    deltaY = 0;
    progress = 0;
    armed = false;
    return getState();
  }

  function onStart({
    x = 0,
    y = 0,
    safeTop = 0,
    touchCount = 1,
    scrollTop = 0,
    zoomScale = 1,
    blocked = false,
  } = {}) {
    reset();
    if (blocked || touchCount !== 1 || scrollTop > 2 || zoomScale > 1.02) {
      return getState();
    }
    const bandStart = Math.max(minTopPx, Number.isFinite(safeTop) ? safeTop : 0);
    const bandEnd = bandStart + bandHeightPx;
    if (!Number.isFinite(y) || y < bandStart || y > bandEnd) {
      return getState();
    }
    active = true;
    startX = Number.isFinite(x) ? x : 0;
    startY = y;
    return getState();
  }

  function onMove({ x = 0, y = 0, blocked = false } = {}) {
    if (!active) return getState();
    if (blocked) {
      return reset();
    }
    const dx = (Number.isFinite(x) ? x : startX) - startX;
    const dy = (Number.isFinite(y) ? y : startY) - startY;
    if (dy < -6) {
      return reset();
    }
    if (Math.abs(dx) > 12 && dy < Math.abs(dx) * axisRatio) {
      return reset();
    }
    deltaY = Math.max(0, dy);
    progress = Math.min(1, deltaY / thresholdPx);
    armed = dy >= thresholdPx && dy > Math.abs(dx) * axisRatio;
    return getState();
  }

  function onEnd() {
    const triggered = active && armed;
    reset();
    return { triggered };
  }

  function onCancel() {
    return reset();
  }

  return {
    onStart,
    onMove,
    onEnd,
    onCancel,
    getState,
  };
}

export function resolveBookmarkTargetCharacter(bm, sections, bookCharCount) {
  if (!sections?.length) return null;
  if (bm.engine !== 'komga' && typeof bm.characterOffset === 'number' && bm.characterOffset > 0) {
    return Math.min(Math.max(0, Math.round(bm.characterOffset)), bookCharCount || bm.characterOffset);
  }
  const targetHref = normalizeChapterHref(bm.chapterHref || '');
  if (targetHref) {
    const section = sections.find((entry) => normalizeChapterHref(entry.reference) === targetHref);
    if (section) {
      const prog = typeof bm.progression === 'number' && Number.isFinite(bm.progression)
        ? Math.min(1, Math.max(0, bm.progression))
        : 0;
      const secStart = section.startCharacter ?? 0;
      const secChars = section.characters ?? 0;
      return Math.round(secStart + secChars * prog);
    }
  }
  if (bm.engine !== 'komga' && bm.characterOffset === 0) {
    return 0;
  }
  return null;
}
