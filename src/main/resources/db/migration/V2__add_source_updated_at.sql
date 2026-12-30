-- Adds per-record source timestamp for v1 (2026-12-20 baseline) vs v2 overlap precedence.
ALTER TABLE golden_members
    ADD COLUMN IF NOT EXISTS source_updated_at TIMESTAMP WITH TIME ZONE;
