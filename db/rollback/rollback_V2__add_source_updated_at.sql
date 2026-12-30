-- Manual rollback for V2 (kept outside db/migration so Flyway ignores it).
ALTER TABLE golden_members
    DROP COLUMN IF EXISTS source_updated_at;
