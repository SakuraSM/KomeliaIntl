/**
 * @license BSD-3-Clause
 * Copyright (c) 2024, ッツ Reader Authors
 * All rights reserved.
 */

export const READER_ANNOTATION_TYPE_HIGHLIGHT = 'highlight' as const;
export const DEFAULT_READER_HIGHLIGHT_COLOR = '#facc15';
export const DEFAULT_READER_ANNOTATION_STYLE = 'highlight' as const;

export type ReaderAnnotationType = typeof READER_ANNOTATION_TYPE_HIGHLIGHT;
export type ReaderAnnotationStyle = 'highlight' | 'underline' | 'wavy';

export interface ReaderAnnotation {
  id: string;
  type: ReaderAnnotationType;
  bookId: string;
  chapterReference: string;
  chapterTitle?: string;
  chapterIndex: number;
  startCharacter: number;
  endCharacter: number;
  text: string;
  noteText?: string;
  color: string;
  style?: ReaderAnnotationStyle;
  locatorJson?: string | null;
  createdAt: number;
  updatedAt: number;
}

export type ReaderAnnotationsByBook = Record<string, ReaderAnnotation[]>;
