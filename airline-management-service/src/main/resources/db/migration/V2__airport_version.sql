-- Optimistic locking for admin changes (SPEC-001, BR-13). Internal only; never sent to clients.
ALTER TABLE airport ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
