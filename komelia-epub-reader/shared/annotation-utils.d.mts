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
