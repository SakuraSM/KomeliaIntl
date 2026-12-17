export interface ReadingPoint {
  index: number;
  dom: string;
}

export class JumpHistory {
  private origin?: ReadingPoint;
  private last?: ReadingPoint;
  private turns: number = 0;

  record(point: ReadingPoint): void {
    this.origin = point;
    this.last = undefined;
    this.turns = 0;
  }

  observe(point: ReadingPoint): boolean {
    if (!this.origin) return false;
    if (this.last && (this.last.index !== point.index || this.last.dom !== point.dom)) {
      this.turns++;
      if (this.turns >= 12) this.clear();
    }
    this.last = point;
    return this.origin !== undefined;
  }

  target(): ReadingPoint | undefined {
    return this.origin;
  }

  clear(): void {
    this.origin = undefined;
  }
}

export function readerBrightness(value: number): number {
  return Number.isFinite(value) && value >= 0 ? Math.min(1, Math.max(0.01, value)) : -1;
}

export interface ReaderNote {
  point: ReadingPoint;
  chapter: string;
  paragraph?: number;
  offset?: number;
  style?: number;
  quote?: string;
  text: string;
  created: number;
}

export interface ChapterMatch {
  index: number;
  chapter: string;
  snippet: string;
}

export function chapterSnippet(text: string, query: string): string {
  const term = query.trim().toLowerCase();
  if (!term) return '';
  const index = text.toLowerCase().indexOf(term);
  if (index < 0) return '';
  const start = Math.max(index - 36, 0);
  const end = Math.min(text.length, index + term.length + 48);
  return (start > 0 ? '…' : '') + text.slice(start, end) + (end < text.length ? '…' : '');
}

export interface MarkedText {
  value: string;
  style: number;
  created: number;
}

// Do not guess a new location if a replacement EPUB has changed the quoted text.
export function markParagraph(text: string, index: number, paragraph: number, notes: ReaderNote[]): MarkedText[] {
  const ranges = notes.filter((note: ReaderNote) => note.point.index === index && note.paragraph === paragraph &&
    !!note.quote && note.offset !== undefined && note.offset >= 0 && text.startsWith(note.quote, note.offset));
  ranges.sort((a: ReaderNote, b: ReaderNote) => (a.offset ?? 0) - (b.offset ?? 0) || b.created - a.created);
  const spans: MarkedText[] = [];
  let cursor = 0;
  for (const note of ranges) {
    const start = note.offset ?? 0;
    const end = start + (note.quote || '').length;
    if (end <= cursor) continue;
    if (start > cursor) spans.push({ value: text.slice(cursor, start), style: -1, created: 0 });
    spans.push({ value: text.slice(Math.max(start, cursor), end), style: note.style ?? 0, created: note.created });
    cursor = end;
  }
  if (cursor < text.length) spans.push({ value: text.slice(cursor), style: -1, created: 0 });
  return spans;
}

// Only the latest navigation target may advance progress. Prefetched pages can
// finish before navigation, and each half of a spread renders independently.
export class ReaderProgressGate {
  private ready: Set<number> = new Set<number>();
  private pending: number[] = [];

  rendered(page: number, success: boolean): void {
    if (success) this.ready.add(page);
    else this.ready.delete(page);
  }

  select(pages: number[]): void {
    this.pending = pages;
  }

  take(): number[] {
    if (!this.pending.length || !this.pending.every((page: number) => this.ready.has(page))) return [];
    const result = this.pending;
    this.pending = [];
    return result;
  }
}
