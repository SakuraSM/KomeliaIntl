CREATE TABLE IF NOT EXISTS ReaderBookmark
(
    id               TEXT    NOT NULL PRIMARY KEY,
    book_id          TEXT    NOT NULL,
    book_title       TEXT    NOT NULL DEFAULT '',
    chapter_href     TEXT    NOT NULL,
    chapter_title    TEXT    NOT NULL DEFAULT '',
    label            TEXT    NOT NULL DEFAULT '',
    excerpt          TEXT    NOT NULL DEFAULT '',
    progression      REAL             DEFAULT NULL,
    character_offset INTEGER NOT NULL DEFAULT 0,
    locator_json     TEXT             DEFAULT NULL,
    engine           TEXT    NOT NULL DEFAULT '',
    created_at       INTEGER NOT NULL,
    updated_at       INTEGER NOT NULL,
    deleted_at       INTEGER          DEFAULT NULL,
    sync_version     INTEGER NOT NULL DEFAULT 1
);

CREATE INDEX IF NOT EXISTS idx_reader_bookmark_book
    ON ReaderBookmark (book_id, deleted_at, created_at DESC);
