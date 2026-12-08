export type AnnotationStyle = 'highlight' | 'underline' | 'wavy';

export interface AnnotationColorOption {
  value: string;
  label: string;
}

export const ANNOTATION_COLORS: AnnotationColorOption[];
export const ANNOTATION_STYLES: AnnotationStyle[];
export const ANNOTATION_MARK_CSS: string;

export function normalizeChapterHref(href: string | undefined | null): string;
export function wrapRangeTextNodes(
  doc: Document,
  range: Range,
  createMark: (isLast: boolean) => HTMLElement,
): HTMLElement[];
export function renderQuoteCardDataUrl(options: {
  quote: string;
  note?: string;
  bookTitle?: string;
  chapterTitle?: string;
  theme?: 'light' | 'sepia' | 'dark';
}): string;
