export type AnnotationStyle = 'highlight' | 'underline' | 'wavy';
export type QuoteCardTheme = 'light' | 'sepia' | 'dark';

export interface AnnotationColorOption {
  value: string;
  label: string;
}

export interface QuoteCardRenderOptions {
  quote: string;
  note?: string;
  bookTitle?: string;
  chapterTitle?: string;
  theme?: QuoteCardTheme;
  accentColor?: string;
}

export const ANNOTATION_COLORS: AnnotationColorOption[];
export const ANNOTATION_STYLES: AnnotationStyle[];
export const QUOTE_CARD_THEMES: QuoteCardTheme[];
export const ANNOTATION_MARK_CSS: string;

export function normalizeChapterHref(href: string | undefined | null): string;
export function wrapRangeTextNodes(
  doc: Document,
  range: Range,
  createMark: (isLast: boolean) => HTMLElement,
): HTMLElement[];
export function renderQuoteCardToCanvas(
  canvas: HTMLCanvasElement | null | undefined,
  options: QuoteCardRenderOptions,
): { width: number; height: number } | null;
export function renderQuoteCardDataUrl(options: QuoteCardRenderOptions): string;

export const STUDY_NAVIGATION_COOLDOWN_MS: number;

export interface StudyNavigationGuardOptions {
  studyUiOpen?: boolean;
  hasSelection?: boolean;
  hadSelectionAtGestureStart?: boolean;
  isStudyTarget?: boolean;
  now?: number;
  suppressUntil?: number;
}

export interface FloatingPopoverRect {
  left: number;
  top: number;
  right?: number;
  bottom: number;
  width: number;
  height?: number;
}

export interface FloatingPopoverPositionOptions {
  anchorRect: FloatingPopoverRect;
  viewportWidth: number;
  viewportHeight: number;
  popoverWidth: number;
  popoverHeight: number;
  safeTop?: number;
  safeBottom?: number;
  margin?: number;
  gap?: number;
}

export function shouldBlockReaderNavigation(options?: StudyNavigationGuardOptions): boolean;
export function setStudyInteractionActive(
  active: boolean,
  root?: { dataset?: Record<string, string | undefined> },
): void;
export function setStudyNavigationCooldown(
  durationMs?: number,
  root?: { dataset?: Record<string, string | undefined> },
  now?: number,
): number;
export function getStudyNavigationSuppressUntil(
  root?: { dataset?: Record<string, string | undefined> },
): number;
export function selectionToolbarGap(): number;
export function computeFloatingPopoverPosition(
  options: FloatingPopoverPositionOptions,
): { left: number; top: number };

export function chapterTextOffset(annotation: {
  id: string; bookId: string; chapterHref?: string; chapterReference?: string;
  startCharacter: number; endCharacter: number; createdAt: number; locatorJson?: string | null;
}, sectionStart?: number): number;
export function nearestQuoteIndex(text: string, quote: string, expected?: number): number;
