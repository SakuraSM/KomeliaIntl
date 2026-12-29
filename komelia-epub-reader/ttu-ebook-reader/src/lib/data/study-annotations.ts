import {BehaviorSubject} from 'rxjs';
import {annotationsByBook$} from '$lib/data/store';
import {
  DEFAULT_READER_ANNOTATION_STYLE,
  DEFAULT_READER_HIGHLIGHT_COLOR,
  READER_ANNOTATION_TYPE_HIGHLIGHT,
  type ReaderAnnotation,
} from '$lib/data/reader-annotation';
import {externalFunctions, type NativeReaderAnnotationDto} from '$lib/external';
import {
  getBookAnnotations,
  removeBookAnnotation,
  upsertBookAnnotation,
} from '$lib/functions/reader-interactions';
import {normalizeChapterHref} from '../../../../shared/annotation-utils.mjs';

export const studyAnnotations$ = new BehaviorSubject<ReaderAnnotation[]>([]);

function fromNativeDto(dto: NativeReaderAnnotationDto, fallbackBookId: string): ReaderAnnotation {
  return {
    id: dto.id,
    type: READER_ANNOTATION_TYPE_HIGHLIGHT,
    bookId: dto.bookId || fallbackBookId,
    chapterReference: dto.chapterHref,
    chapterTitle: dto.chapterTitle || '',
    chapterIndex: 0,
    startCharacter: dto.startCharacter ?? 0,
    endCharacter: dto.endCharacter ?? 0,
    text: dto.quoteText,
    noteText: dto.noteText || '',
    color: dto.color || DEFAULT_READER_HIGHLIGHT_COLOR,
    style: dto.style || DEFAULT_READER_ANNOTATION_STYLE,
    locatorJson: dto.locatorJson ?? null,
    createdAt: dto.createdAt ?? Date.now(),
    updatedAt: dto.updatedAt ?? Date.now(),
  };
}

function toNativeDto(annotation: ReaderAnnotation): NativeReaderAnnotationDto {
  return {
    id: annotation.id,
    bookId: annotation.bookId,
    chapterHref: normalizeChapterHref(annotation.chapterReference) || annotation.chapterReference,
    chapterTitle: annotation.chapterTitle || '',
    quoteText: annotation.text,
    noteText: annotation.noteText || '',
    color: annotation.color || DEFAULT_READER_HIGHLIGHT_COLOR,
    style: annotation.style || DEFAULT_READER_ANNOTATION_STYLE,
    startCharacter: annotation.startCharacter,
    endCharacter: annotation.endCharacter,
    locatorJson: annotation.locatorJson ?? null,
    createdAt: annotation.createdAt,
    updatedAt: annotation.updatedAt,
  };
}

export async function loadStudyAnnotations(bookId: string): Promise<ReaderAnnotation[]> {
  if (!bookId) {
    studyAnnotations$.next([]);
    return [];
  }
  const nativeList = await externalFunctions.getBookAnnotations();
  if (nativeList !== null) {
    const mapped = nativeList.map((dto) => fromNativeDto(dto, bookId));
    studyAnnotations$.next(mapped);
    return mapped;
  }
  const local = getBookAnnotations(annotationsByBook$.getValue(), bookId);
  studyAnnotations$.next(local);
  return local;
}

export async function saveStudyAnnotation(annotation: ReaderAnnotation): Promise<ReaderAnnotation[]> {
  if (externalFunctions.hasStudyBridge()) {
    const updated = await externalFunctions.upsertBookAnnotation(toNativeDto(annotation));
    if (updated === null) {
      throw new Error('Annotation bridge unavailable');
    }
    const mapped = updated.map((dto) => fromNativeDto(dto, annotation.bookId));
    studyAnnotations$.next(mapped);
    return mapped;
  }
  const nextMap = upsertBookAnnotation(annotationsByBook$.getValue(), annotation);
  annotationsByBook$.next(nextMap);
  const local = getBookAnnotations(nextMap, annotation.bookId);
  studyAnnotations$.next(local);
  return local;
}

export async function deleteStudyAnnotation(bookId: string, annotationId: string): Promise<ReaderAnnotation[]> {
  if (externalFunctions.hasStudyBridge()) {
    const updated = await externalFunctions.deleteBookAnnotation(bookId, annotationId);
    if (updated === null) {
      throw new Error('Annotation bridge unavailable');
    }
    const mapped = updated.map((dto) => fromNativeDto(dto, bookId));
    studyAnnotations$.next(mapped);
    return mapped;
  }
  const nextMap = removeBookAnnotation(annotationsByBook$.getValue(), bookId, annotationId);
  annotationsByBook$.next(nextMap);
  const local = getBookAnnotations(nextMap, bookId);
  studyAnnotations$.next(local);
  return local;
}

export async function exportStudyAnnotationsMarkdown(bookTitle: string): Promise<{markdown: string; count: number}> {
  const nativeResult = await externalFunctions.exportBookAnnotationsMarkdown();
  if (nativeResult !== null) {
    if (!nativeResult.copiedToClipboard) {
      await externalFunctions.copyReaderText(nativeResult.markdown).catch(() => false);
    }
    return {markdown: nativeResult.markdown, count: nativeResult.count};
  }
  const items = studyAnnotations$.getValue();
  const lines = [`# ${bookTitle || 'Untitled'}`, '', `共 ${items.length} 条划线/笔记`];
  for (const item of items) {
    if (item.chapterTitle) {
      lines.push('', `## ${item.chapterTitle}`);
    }
    lines.push('', `> ${item.text}`);
    if (item.noteText?.trim()) {
      lines.push('', `- 笔记：${item.noteText.trim()}`);
    }
  }
  const markdown = lines.join('\n');
  await externalFunctions.copyReaderText(markdown).catch(() => false);
  return {markdown, count: items.length};
}
