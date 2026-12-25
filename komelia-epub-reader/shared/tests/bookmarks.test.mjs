import test from 'node:test';
import assert from 'node:assert/strict';
import {
  PULL_BOOKMARK_BAND_HEIGHT_PX,
  PULL_BOOKMARK_THRESHOLD_PX,
  createPullDownBookmarkRecognizer,
  extractReadableExcerpt,
  findMatchingBookmark,
  matchesBookmarkLocation,
  resolveBookmarkTargetCharacter,
} from '../bookmarks.mjs';

test('matchesBookmarkLocation supports normalized hrefs and multiple bookmarks per chapter', () => {
  const b1 = {
    id: 'b1',
    chapterHref: 'OEBPS/ch1.xhtml',
    progression: 0.12,
    characterOffset: 1200,
    deletedAt: null,
  };
  const b2 = {
    id: 'b2',
    chapterHref: 'OEBPS/ch1.xhtml',
    progression: 0.72,
    characterOffset: 7200,
    deletedAt: null,
  };

  assert.equal(
    matchesBookmarkLocation(b1, {
      chapterHref: 'http://127.0.0.1:25600/api/v1/books/book-1/resource/OEBPS/ch1.xhtml#p1',
      progression: 0.13,
      characterOffset: 1220,
    }),
    true,
  );
  assert.equal(
    matchesBookmarkLocation(b1, {
      chapterHref: 'OEBPS/ch1.xhtml',
      progression: 0.72,
      characterOffset: 7200,
    }),
    false,
  );
  assert.equal(
    findMatchingBookmark([b1, b2], {
      chapterHref: 'OEBPS/ch1.xhtml',
      progression: 0.725,
    })?.id,
    'b2',
  );
  assert.equal(
    findMatchingBookmark([{ ...b1, deletedAt: 100 }], {
      chapterHref: 'OEBPS/ch1.xhtml',
      progression: 0.12,
    }),
    null,
  );
  assert.equal(
    findMatchingBookmark(
      [
        { chapterHref: 'OEBPS/ch2.xhtml', characterOffset: 500 },
        { chapterHref: 'OEBPS/ch2.xhtml', characterOffset: 2400 },
      ],
      { chapterHref: 'OEBPS/ch2.xhtml', characterOffset: 2430 },
    )?.characterOffset,
    2400,
  );
});

test('extractReadableExcerpt normalizes whitespace and truncates cleanly', () => {
  assert.equal(extractReadableExcerpt('  海风  \n\t 吹过   码头。 ', 20), '海风 吹过 码头。');
  assert.equal(extractReadableExcerpt('1234567890', 5), '12345…');
  assert.equal(extractReadableExcerpt('   ', 10), '');
});

test('pull-down recognizer enforces safe zone, thresholds, axis lock, single fire, and conflict guards', () => {
  const recognizer = createPullDownBookmarkRecognizer();

  // Inside system status bar / safeTop (< 36): ignored
  assert.equal(recognizer.onStart({ x: 180, y: 20, safeTop: 36 }).active, false);

  // Too far below the safe band (> 36 + 48): ignored
  assert.equal(
    recognizer.onStart({ x: 180, y: 36 + PULL_BOOKMARK_BAND_HEIGHT_PX + 8, safeTop: 36 }).active,
    false,
  );

  // Non-top vertical scroll, multi-touch, zoom, or blocked UI: ignored
  assert.equal(recognizer.onStart({ x: 180, y: 50, safeTop: 36, scrollTop: 20 }).active, false);
  assert.equal(recognizer.onStart({ x: 180, y: 50, safeTop: 36, touchCount: 2 }).active, false);
  assert.equal(recognizer.onStart({ x: 180, y: 50, safeTop: 36, zoomScale: 1.5 }).active, false);
  assert.equal(recognizer.onStart({ x: 180, y: 50, safeTop: 36, blocked: true }).active, false);

  // Valid pull down exceeding threshold fires once
  assert.equal(recognizer.onStart({ x: 180, y: 48, safeTop: 36 }).active, true);
  let move = recognizer.onMove({ x: 184, y: 48 + PULL_BOOKMARK_THRESHOLD_PX - 10 });
  assert.equal(move.active, true);
  assert.equal(move.armed, false);
  move = recognizer.onMove({ x: 190, y: 48 + PULL_BOOKMARK_THRESHOLD_PX + 8 });
  assert.equal(move.armed, true);
  assert.equal(move.progress, 1);
  assert.deepEqual(recognizer.onEnd(), { triggered: true });
  assert.equal(recognizer.getState().active, false);
  assert.deepEqual(recognizer.onEnd(), { triggered: false });

  // Horizontal swipe cancels gesture
  recognizer.onStart({ x: 180, y: 48, safeTop: 36 });
  move = recognizer.onMove({ x: 240, y: 68 });
  assert.equal(move.active, false);
  assert.deepEqual(recognizer.onEnd(), { triggered: false });

  // Blocked mid-gesture (e.g., modal/selection appeared) cancels cleanly
  recognizer.onStart({ x: 180, y: 48, safeTop: 36 });
  recognizer.onMove({ x: 180, y: 120 });
  assert.equal(recognizer.onMove({ x: 180, y: 130, blocked: true }).active, false);
  assert.deepEqual(recognizer.onEnd(), { triggered: false });
});

test('missing Komga chapter never uses the default zero offset as a TTU position', () => {
  const sections = [{reference: 'ch2.xhtml', startCharacter: 200, characters: 80}];
  const bm = {engine: 'komga', chapterHref: 'ch1.xhtml', progression: 0.5, characterOffset: 0};
  assert.equal(resolveBookmarkTargetCharacter(bm, sections, 280), null);
  assert.equal(resolveBookmarkTargetCharacter({...bm, chapterHref: 'ch2.xhtml#anchor'}, sections, 280), 240);
  assert.equal(resolveBookmarkTargetCharacter({...bm, engine: 'ttsu'}, sections, 280), 0);
});
