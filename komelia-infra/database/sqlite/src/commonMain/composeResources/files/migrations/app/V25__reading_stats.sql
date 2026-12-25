CREATE TABLE IF NOT EXISTS ReadingSessionRecord
(
    id             TEXT    NOT NULL PRIMARY KEY,
    book_id        TEXT    NOT NULL,
    book_title     TEXT    NOT NULL DEFAULT '',
    reader_kind    TEXT    NOT NULL DEFAULT 'epub',
    start_utc_ms   INTEGER NOT NULL,
    end_utc_ms     INTEGER NOT NULL,
    elapsed_ms     INTEGER NOT NULL,
    local_date     TEXT    NOT NULL,
    timezone_id    TEXT    NOT NULL DEFAULT 'UTC',
    offset_minutes INTEGER NOT NULL DEFAULT 0,
    end_reason     TEXT    NOT NULL DEFAULT 'closed',
    created_at     INTEGER NOT NULL,
    updated_at     INTEGER NOT NULL,
    deleted_at     INTEGER          DEFAULT NULL,
    sync_version   INTEGER NOT NULL DEFAULT 1
);

CREATE INDEX IF NOT EXISTS idx_reading_session_date
    ON ReadingSessionRecord (deleted_at, local_date, start_utc_ms);

CREATE INDEX IF NOT EXISTS idx_reading_session_book
    ON ReadingSessionRecord (book_id, deleted_at, start_utc_ms);

CREATE TABLE IF NOT EXISTS ReadingCompletionRecord
(
    id           TEXT    NOT NULL PRIMARY KEY,
    book_id      TEXT    NOT NULL,
    book_title   TEXT    NOT NULL DEFAULT '',
    completed_at INTEGER NOT NULL,
    local_date   TEXT    NOT NULL,
    source       TEXT    NOT NULL DEFAULT 'reader',
    updated_at   INTEGER NOT NULL,
    deleted_at   INTEGER          DEFAULT NULL,
    sync_version INTEGER NOT NULL DEFAULT 1
);

CREATE INDEX IF NOT EXISTS idx_reading_completion_book
    ON ReadingCompletionRecord (book_id, deleted_at, completed_at DESC);

CREATE TABLE IF NOT EXISTS ReadingGoalSettings
(
    scope_id        TEXT    NOT NULL PRIMARY KEY,
    minutes_per_day INTEGER NOT NULL DEFAULT 30,
    updated_at      INTEGER NOT NULL,
    sync_version    INTEGER NOT NULL DEFAULT 1
);
