-- Which app asked: the name of its API key, or 'Dashboard' for a person. We did not write it down before.
ALTER TABLE request_logs ADD COLUMN app TEXT NOT NULL DEFAULT 'Unknown';
