-- WrappiZ: Plain-column generated profile_scope unique constraints for PostgREST / Supabase JS idempotent .upsert()
-- Preserves all historical UNASSIGNED (instagram_profile_id IS NULL) records without duplication on repeated syncs.

ALTER TABLE recognized_reels
    ADD COLUMN IF NOT EXISTS profile_scope TEXT GENERATED ALWAYS AS (COALESCE(instagram_profile_id::text, 'UNASSIGNED')) STORED;

ALTER TABLE daily_stats
    ADD COLUMN IF NOT EXISTS profile_scope TEXT GENERATED ALWAYS AS (COALESCE(instagram_profile_id::text, 'UNASSIGNED')) STORED;

ALTER TABLE monthly_recaps
    ADD COLUMN IF NOT EXISTS profile_scope TEXT GENERATED ALWAYS AS (COALESCE(instagram_profile_id::text, 'UNASSIGNED')) STORED;

ALTER TABLE annual_recaps
    ADD COLUMN IF NOT EXISTS profile_scope TEXT GENERATED ALWAYS AS (COALESCE(instagram_profile_id::text, 'UNASSIGNED')) STORED;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_recognized_reels_sync_scope') THEN
        ALTER TABLE recognized_reels
            ADD CONSTRAINT uq_recognized_reels_sync_scope UNIQUE (user_id, device_key, profile_scope, content_fingerprint);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_daily_stats_sync_scope') THEN
        ALTER TABLE daily_stats
            ADD CONSTRAINT uq_daily_stats_sync_scope UNIQUE (user_id, profile_scope, date_iso);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_monthly_recaps_sync_scope') THEN
        ALTER TABLE monthly_recaps
            ADD CONSTRAINT uq_monthly_recaps_sync_scope UNIQUE (user_id, profile_scope, year_month);
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_annual_recaps_sync_scope') THEN
        ALTER TABLE annual_recaps
            ADD CONSTRAINT uq_annual_recaps_sync_scope UNIQUE (user_id, profile_scope, year);
    END IF;
END $$;
