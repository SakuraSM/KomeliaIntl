ALTER TABLE ReaderAnnotation ADD COLUMN book_title TEXT NOT NULL DEFAULT '';
ALTER TABLE ReaderAnnotation ADD COLUMN book_author TEXT NOT NULL DEFAULT '';
ALTER TABLE ReaderAnnotation ADD COLUMN deleted_at INTEGER DEFAULT NULL;
ALTER TABLE ReaderAnnotation ADD COLUMN sync_version INTEGER NOT NULL DEFAULT 1;

CREATE INDEX IF NOT EXISTS idx_reader_annotation_updated_at
    ON ReaderAnnotation (deleted_at, updated_at DESC);
