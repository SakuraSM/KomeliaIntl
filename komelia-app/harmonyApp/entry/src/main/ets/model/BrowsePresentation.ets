import { KomgaBook } from './KomgaModels';
import { naturalNameCompare } from './LocalContentModels';

export interface AdjacentBooks {
  previous?: KomgaBook;
  next?: KomgaBook;
}

export function adjacentBooks(book: KomgaBook, books: KomgaBook[]): AdjacentBooks {
  const series = books.filter(value => value.seriesId === book.seriesId && value.libraryId === book.libraryId &&
    !value.deleted).sort((a, b) => a.metadata.numberSort - b.metadata.numberSort ||
      naturalNameCompare(a.name, b.name) || naturalNameCompare(a.id, b.id));
  const index = series.findIndex(value => value.id === book.id);
  if (index < 0) return {};
  return { previous: series[index - 1], next: series[index + 1] };
}
