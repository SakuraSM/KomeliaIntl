ALTER TABLE AppSettings ADD COLUMN reader_keep_screen_on INTEGER NOT NULL DEFAULT 0;
ALTER TABLE AppSettings ADD COLUMN reader_screen_brightness REAL;
ALTER TABLE AppSettings ADD COLUMN reader_status_bar_enabled INTEGER NOT NULL DEFAULT 1;
