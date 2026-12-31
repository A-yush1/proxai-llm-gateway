-- Who answered. Empty when the answer came from the cache, or when there was none.
ALTER TABLE request_logs ADD COLUMN provider TEXT;
