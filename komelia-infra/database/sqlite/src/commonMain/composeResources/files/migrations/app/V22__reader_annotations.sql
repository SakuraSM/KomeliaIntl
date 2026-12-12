CREATE TABLE IF NOT EXISTS ReaderAnnotation
(
    id              TEXT    NOT NULL PRIMARY KEY,
    book_id         TEXT    NOT NULL,
    chapter_href    TEXT    NOT NULL,
    chapter_title   TEXT    NOT NULL DEFAULT '',
    quote_text      TEXT    NOT NULL,
    note_text       TEXT    NOT NULL DEFAULT '',
    color           TEXT    NOT NULL DEFAULT '#facc15',
    style           TEXT    NOT NULL DEFAULT 'highlight',
    start_character INTEGER NOT NULL DEFAULT 0,
    end_character   INTEGER NOT NULL DEFAULT 0,
    locator_json    TEXT             DEFAULT NULL,
    created_at      INTEGER NOT NULL,
    updated_at      INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reader_annotation_book_id
    ON ReaderAnnotation (book_id, start_character, created_at);
