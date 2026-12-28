export const ANNOTATION_COLORS = [
  { value: '#facc15', label: 'Amber' },
  { value: '#4ade80', label: 'Green' },
  { value: '#60a5fa', label: 'Blue' },
  { value: '#f472b6', label: 'Pink' },
  { value: '#c084fc', label: 'Purple' },
];

export const ANNOTATION_STYLES = ['highlight', 'underline', 'wavy'];

export const QUOTE_CARD_THEMES = ['light', 'sepia', 'dark'];

const QUOTE_CARD_PALETTES = {
  light: { bg: '#f1f5f9', card: '#ffffff', ink: '#13283e', muted: '#52657a', accent: '#00638d', border: '#d8e1eb' },
  sepia: { bg: '#f3ebd8', card: '#faf4e6', ink: '#3b2f23', muted: '#7a6855', accent: '#b45309', border: '#e2d4b7' },
  dark: { bg: '#151921', card: '#1d2430', ink: '#edf2f7', muted: '#94a3b8', accent: '#60a5fa', border: '#2e384a' },
};

// TTU stores book-wide offsets, whereas Readium uses chapter-local offsets.
export function chapterTextOffset(annotation, sectionStart = 0) {
  if (annotation.locatorJson) {
    try {
      const locator = JSON.parse(annotation.locatorJson);
      if (Number.isSafeInteger(locator?.komeliaChapterOffset) && locator.komeliaChapterOffset >= 0) {
        return locator.komeliaChapterOffset;
      }
      if (locator?.locations) return annotation.startCharacter;
    } catch {
      // Older imports can lack a usable locator.
    }
  }

  // Beta.1 TTU IDs included the original local range. Only accept a fully
  // matching generated ID and range length, never arbitrary numeric suffixes.
  const href = normalizeChapterHref(annotation.chapterHref || annotation.chapterReference);
  const prefix = `${annotation.bookId}:${href}:`;
  if (href && annotation.id?.startsWith(prefix)) {
    const [start, end] = annotation.id.slice(prefix.length).split(':').map(Number);
    if (Number.isSafeInteger(start) && start >= 0 && end > start &&
        end - start === annotation.endCharacter - annotation.startCharacter &&
        annotation.id === `${prefix}${start}:${end}:${annotation.createdAt}`) {
      return start;
    }
  }
  return annotation.startCharacter - sectionStart;
}

export function nearestQuoteIndex(text, quote, expected = 0) {
  if (!quote) return -1;
  const left = text.lastIndexOf(quote, expected);
  const right = text.indexOf(quote, expected);
  if (left < 0) return right;
  if (right < 0) return left;
  return right - expected < expected - left ? right : left;
}

export function normalizeChapterHref(href) {
  if (!href) return '';
  const withoutFragment = String(href).split('#', 1)[0].trim();
  if (!withoutFragment) return '';
  const marker = '/resource/';
  const markerIdx = withoutFragment.indexOf(marker);
  let stripped = withoutFragment;
  if (markerIdx >= 0) {
    stripped = withoutFragment.slice(markerIdx + marker.length);
  } else if (withoutFragment.includes('://')) {
    const afterScheme = withoutFragment.slice(withoutFragment.indexOf('://') + 3);
    const slashIdx = afterScheme.indexOf('/');
    stripped = slashIdx >= 0 ? afterScheme.slice(slashIdx + 1) : afterScheme;
  }
  return stripped.replace(/^\/+/, '');
}

export const ANNOTATION_MARK_CSS = `
[data-reader-mark-id] {
  color: inherit;
  border-radius: 0.16em;
  box-decoration-break: clone;
  -webkit-box-decoration-break: clone;
  cursor: pointer;
}
[data-reader-mark-id][data-reader-mark-style="highlight"] {
  background-color: color-mix(in srgb, var(--reader-mark-color, #facc15) 44%, transparent);
  box-shadow: 0 0 0 0.08em color-mix(in srgb, var(--reader-mark-color, #facc15) 32%, transparent);
}
[data-reader-mark-id][data-reader-mark-style="underline"] {
  background-color: transparent;
  text-decoration: underline;
  text-decoration-style: solid;
  text-decoration-color: var(--reader-mark-color, #facc15);
  text-decoration-thickness: 2px;
  text-underline-offset: 0.2em;
}
[data-reader-mark-id][data-reader-mark-style="wavy"] {
  background-color: transparent;
  text-decoration: underline;
  text-decoration-style: wavy;
  text-decoration-color: var(--reader-mark-color, #facc15);
  text-decoration-thickness: 1.8px;
  text-underline-offset: 0.22em;
}
[data-reader-mark-id][data-reader-mark-end="true"][data-has-note="true"]::after {
  content: '';
  display: inline-block;
  width: 0.42em;
  height: 0.42em;
  margin-inline-start: 0.2em;
  border-radius: 999px;
  background-color: var(--reader-mark-color, #00638d);
  box-shadow: 0 0 0 1px color-mix(in srgb, currentColor 32%, transparent);
  vertical-align: 0.34em;
  text-decoration: none;
  opacity: 0.96;
}
[data-reader-mark-id][data-has-note="true"] [data-reader-mark-id][data-reader-mark-end="true"][data-has-note="true"]::after {
  display: none;
}
mark[data-komelia-search-mark] {
  background-color: rgba(112, 217, 255, 0.36);
  outline: 1px solid rgba(0, 99, 141, 0.7);
  border-radius: 0.15em;
}
`.trim();

export function wrapRangeTextNodes(doc, range, createMark) {
  if (!doc || !range) return [];
  const root = range.commonAncestorContainer.nodeType === 1
    ? range.commonAncestorContainer
    : range.commonAncestorContainer.parentElement;
  if (!root) return [];

  const textNodes = [];
  if (range.startContainer === range.endContainer && range.startContainer.nodeType === 3) {
    textNodes.push({
      node: range.startContainer,
      start: Math.min(range.startOffset, range.endOffset),
      end: Math.max(range.startOffset, range.endOffset),
    });
  } else {
    const walker = doc.createTreeWalker(root, 4 /* NodeFilter.SHOW_TEXT */);
    let current = walker.nextNode();
    let inRange = false;
    while (current) {
      const length = current.nodeValue ? current.nodeValue.length : 0;
      if (current === range.startContainer) {
        inRange = true;
        const end = current === range.endContainer ? range.endOffset : length;
        if (end > range.startOffset) {
          textNodes.push({ node: current, start: range.startOffset, end });
        }
        if (current === range.endContainer) break;
      } else if (current === range.endContainer) {
        if (range.endOffset > 0) {
          textNodes.push({ node: current, start: 0, end: range.endOffset });
        }
        break;
      } else if (inRange && length > 0 && current.nodeValue.trim().length > 0) {
        const parentEl = current.parentElement;
        if (parentEl && !parentEl.closest('script, style, rt')) {
          textNodes.push({ node: current, start: 0, end: length });
        }
      }
      current = walker.nextNode();
    }
  }

  const created = [];
  for (let i = 0; i < textNodes.length; i += 1) {
    const { node, start, end } = textNodes[i];
    if (!node.parentNode || end <= start) continue;
    let target = node;
    if (start > 0) {
      target = target.splitText(start);
    }
    const spanLen = end - start;
    if (target.length > spanLen) {
      target.splitText(spanLen);
    }
    if (!target.nodeValue || target.nodeValue.trim().length === 0) continue;
    const mark = createMark(i === textNodes.length - 1);
    target.parentNode.insertBefore(mark, target);
    mark.appendChild(target);
    created.push(mark);
  }
  return created;
}

function wrapCanvasLines(ctx, text, maxWidth) {
  const lines = [];
  const paragraphs = String(text || '').split(/\r?\n/);
  for (const paragraph of paragraphs) {
    if (!paragraph.trim()) {
      lines.push('');
      continue;
    }
    let current = '';
    for (const ch of Array.from(paragraph)) {
      const candidate = current + ch;
      if (ctx.measureText(candidate).width > maxWidth && current.length > 0) {
        lines.push(current);
        current = ch;
      } else {
        current = candidate;
      }
    }
    if (current) lines.push(current);
  }
  return lines;
}

function drawRoundedCardRect(ctx, x, y, width, height, radius) {
  if (typeof ctx.roundRect === 'function') {
    ctx.beginPath();
    ctx.roundRect(x, y, width, height, radius);
    return;
  }
  ctx.beginPath();
  ctx.rect(x, y, width, height);
}

export function renderQuoteCardToCanvas(canvas, {
  quote,
  note = '',
  bookTitle = '',
  chapterTitle = '',
  theme = 'light',
  accentColor = '',
}) {
  if (!canvas || typeof canvas.getContext !== 'function') return null;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  const palette = QUOTE_CARD_PALETTES[theme] || QUOTE_CARD_PALETTES.light;
  const resolvedAccent = typeof accentColor === 'string' && accentColor.trim() ? accentColor.trim() : palette.accent;

  const width = 720;
  const paddingX = 64;
  const contentWidth = width - paddingX * 2;
  ctx.font = '400 28px "Noto Serif CJK SC", "Songti SC", Georgia, serif';
  const quoteLines = wrapCanvasLines(ctx, quote, contentWidth - 16).slice(0, 18);

  ctx.font = '400 22px "Noto Sans CJK SC", system-ui, sans-serif';
  const noteLines = note && note.trim() ? wrapCanvasLines(ctx, note.trim(), contentWidth - 20).slice(0, 8) : [];

  const quoteHeight = quoteLines.length * 46;
  const noteHeight = noteLines.length > 0 ? 52 + noteLines.length * 34 : 0;
  const height = Math.max(460, 210 + quoteHeight + noteHeight + 130);

  const scale = 2;
  if (canvas.width !== width * scale) canvas.width = width * scale;
  if (canvas.height !== height * scale) canvas.height = height * scale;
  if (typeof ctx.setTransform === 'function') {
    ctx.setTransform(scale, 0, 0, scale, 0, 0);
  } else {
    ctx.scale(scale, scale);
  }

  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, width, height);

  ctx.fillStyle = palette.card;
  ctx.strokeStyle = palette.border;
  ctx.lineWidth = 2;
  const inset = 28;
  drawRoundedCardRect(ctx, inset, inset, width - inset * 2, height - inset * 2, 24);
  ctx.fill();
  ctx.stroke();

  ctx.fillStyle = resolvedAccent;
  drawRoundedCardRect(ctx, paddingX, 56, 36, 4, 2);
  ctx.fill();

  ctx.font = '700 54px Georgia, serif';
  ctx.textAlign = 'left';
  ctx.fillText('“', paddingX - 4, 124);

  ctx.fillStyle = palette.ink;
  ctx.font = '400 28px "Noto Serif CJK SC", "Songti SC", Georgia, serif';
  let y = 170;
  for (const line of quoteLines) {
    ctx.fillText(line, paddingX, y);
    y += 46;
  }

  if (noteLines.length > 0) {
    y += 16;
    ctx.strokeStyle = palette.border;
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(paddingX, y);
    ctx.lineTo(width - paddingX, y);
    ctx.stroke();
    y += 38;

    ctx.fillStyle = resolvedAccent;
    ctx.fillRect(paddingX, y - 20, 4, noteLines.length * 34 - 8);

    ctx.fillStyle = palette.muted;
    ctx.font = '400 22px "Noto Sans CJK SC", system-ui, sans-serif';
    for (const line of noteLines) {
      ctx.fillText(line, paddingX + 18, y);
      y += 34;
    }
  }

  ctx.strokeStyle = palette.border;
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(paddingX, height - 108);
  ctx.lineTo(width - paddingX, height - 108);
  ctx.stroke();

  ctx.fillStyle = palette.ink;
  ctx.textAlign = 'left';
  ctx.font = '600 22px "Noto Sans CJK SC", system-ui, sans-serif';
  ctx.fillText((bookTitle || 'Komelia').slice(0, 28), paddingX, height - 68);

  if (chapterTitle) {
    ctx.fillStyle = palette.muted;
    ctx.font = '400 18px "Noto Sans CJK SC", system-ui, sans-serif';
    ctx.fillText(chapterTitle.slice(0, 34), paddingX, height - 42);
  }

  ctx.fillStyle = palette.muted;
  ctx.font = '500 16px system-ui, sans-serif';
  ctx.textAlign = 'right';
  ctx.fillText('Komelia Reader', width - paddingX, height - 68);

  return { width, height };
}

export function renderQuoteCardDataUrl(options) {
  if (typeof document === 'undefined') return '';
  const canvas = document.createElement('canvas');
  const rendered = renderQuoteCardToCanvas(canvas, options);
  if (!rendered) return '';
  return canvas.toDataURL('image/png');
}

export const STUDY_NAVIGATION_COOLDOWN_MS = 420;

export function shouldBlockReaderNavigation({
  studyUiOpen = false,
  hasSelection = false,
  hadSelectionAtGestureStart = false,
  isStudyTarget = false,
  now = Date.now(),
  suppressUntil = 0,
} = {}) {
  if (studyUiOpen || hasSelection || hadSelectionAtGestureStart || isStudyTarget) {
    return true;
  }
  return Number.isFinite(suppressUntil) && now < suppressUntil;
}

export function setStudyInteractionActive(
  active,
  root = typeof document !== 'undefined' ? document.documentElement : undefined,
) {
  if (!root?.dataset) return;
  if (active) root.dataset.komeliaStudyActive = 'true';
  else delete root.dataset.komeliaStudyActive;
}

export function setStudyNavigationCooldown(
  durationMs = STUDY_NAVIGATION_COOLDOWN_MS,
  root = typeof document !== 'undefined' ? document.documentElement : undefined,
  now = Date.now(),
) {
  const until = now + Math.max(0, Math.round(durationMs));
  if (root?.dataset) {
    root.dataset.komeliaStudySuppressUntil = String(until);
  }
  return until;
}

export function getStudyNavigationSuppressUntil(
  root = typeof document !== 'undefined' ? document.documentElement : undefined,
) {
  const raw = Number(root?.dataset?.komeliaStudySuppressUntil || '0');
  return Number.isFinite(raw) ? raw : 0;
}

// Leave space for the system Copy/Share toolbar and selection handles.
export function selectionToolbarGap() {
  return document.documentElement.dataset.komeliaPlatform === 'android' ? 84 : 12;
}

export function computeFloatingPopoverPosition({
  anchorRect,
  viewportWidth,
  viewportHeight,
  popoverWidth,
  popoverHeight,
  safeTop = 0,
  safeBottom = 0,
  margin = 12,
  gap = 12,
}) {
  const safeLeft = Math.max(margin, viewportWidth - popoverWidth - margin);
  const centeredLeft = anchorRect.left + anchorRect.width / 2 - popoverWidth / 2;
  const left = Math.max(margin, Math.min(safeLeft, centeredLeft));

  const minTop = safeTop + margin;
  const maxTop = Math.max(minTop, viewportHeight - safeBottom - popoverHeight - margin);
  const aboveTop = anchorRect.top - popoverHeight - gap;
  const belowTop = anchorRect.bottom + gap;

  let top;
  if (aboveTop >= minTop) {
    top = aboveTop;
  } else if (belowTop <= maxTop) {
    top = belowTop;
  } else {
    top = Math.max(minTop, Math.min(maxTop, aboveTop));
  }

  return { left, top };
}
