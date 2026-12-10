-- ReelWrapped Multi-Account Instagram Profile Association & RLS Policies
-- Preserves existing records as unassigned (instagram_profile_id = NULL) with LEGACY_HISTORICAL quality flag.

CREATE TABLE IF NOT EXISTS instagram_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    display_name TEXT NOT NULL,
    avatar_colour TEXT NOT NULL DEFAULT '#A78BFA',
    identification_method TEXT NOT NULL DEFAULT 'USER_LINKED',
    is_preferred BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_confirmed_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_instagram_profiles_user_id ON instagram_profiles(user_id);

ALTER TABLE instagram_profiles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users own instagram_profiles" ON instagram_profiles;
CREATE POLICY "Users own instagram_profiles"
    ON instagram_profiles
    FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- Add nullable profile reference + attribution + quality flags safely without erasing historical data
ALTER TABLE tracking_sessions
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS attribution_status TEXT NOT NULL DEFAULT 'UNASSIGNED',
    ADD COLUMN IF NOT EXISTS data_quality_flag TEXT NOT NULL DEFAULT 'LEGACY_HISTORICAL';

ALTER TABLE recognized_reels
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS data_quality_flag TEXT NOT NULL DEFAULT 'LEGACY_HISTORICAL';

ALTER TABLE daily_stats
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS data_quality_flag TEXT NOT NULL DEFAULT 'LEGACY_HISTORICAL';

ALTER TABLE monthly_recaps
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL;

ALTER TABLE annual_recaps
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL;

ALTER TABLE public_recap_shares
    ADD COLUMN IF NOT EXISTS instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE SET NULL;

-- Replace old single-account unique constraints with profile-scoped unique indexes (preserving NULL unassigned bucket)
ALTER TABLE recognized_reels DROP CONSTRAINT IF EXISTS recognized_reels_user_id_device_key_content_fingerprint_key;
CREATE UNIQUE INDEX IF NOT EXISTS uq_recognized_reels_profile_scope
    ON recognized_reels (
        user_id,
        device_key,
        COALESCE(instagram_profile_id, '00000000-0000-0000-0000-000000000000'::uuid),
        content_fingerprint
    );

ALTER TABLE daily_stats DROP CONSTRAINT IF EXISTS daily_stats_user_id_date_iso_key;
CREATE UNIQUE INDEX IF NOT EXISTS uq_daily_stats_profile_scope
    ON daily_stats (
        user_id,
        COALESCE(instagram_profile_id, '00000000-0000-0000-0000-000000000000'::uuid),
        date_iso
    );

ALTER TABLE monthly_recaps DROP CONSTRAINT IF EXISTS monthly_recaps_user_id_year_month_key;
CREATE UNIQUE INDEX IF NOT EXISTS uq_monthly_recaps_profile_scope
    ON monthly_recaps (
        user_id,
        COALESCE(instagram_profile_id, '00000000-0000-0000-0000-000000000000'::uuid),
        year_month
    );

ALTER TABLE annual_recaps DROP CONSTRAINT IF EXISTS annual_recaps_user_id_year_key;
CREATE UNIQUE INDEX IF NOT EXISTS uq_annual_recaps_profile_scope
    ON annual_recaps (
        user_id,
        COALESCE(instagram_profile_id, '00000000-0000-0000-0000-000000000000'::uuid),
        year
    );
