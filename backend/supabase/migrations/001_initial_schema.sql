-- ReelWrapped Phase 3: Supabase PostgreSQL Schema & Row Level Security
-- Strictly metadata-only: never stores raw screenshots, video, audio, passwords, or DMs.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    display_name TEXT,
    local_only_mode BOOLEAN NOT NULL DEFAULT FALSE,
    retention_days INTEGER NOT NULL DEFAULT 365,
    exclude_creators_on_share BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_key TEXT NOT NULL,
    device_model TEXT,
    android_sdk INTEGER,
    last_sync_at TIMESTAMPTZ,
    UNIQUE(user_id, device_key)
);

CREATE TABLE IF NOT EXISTS tracking_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_key TEXT NOT NULL,
    client_session_id BIGINT NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    reel_count INTEGER NOT NULL DEFAULT 0,
    UNIQUE(user_id, device_key, client_session_id)
);

CREATE TABLE IF NOT EXISTS recognized_reels (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_key TEXT NOT NULL,
    content_fingerprint TEXT NOT NULL,
    official_reel_id TEXT,
    creator_username TEXT,
    audio_label TEXT,
    is_original_audio BOOLEAN NOT NULL DEFAULT FALSE,
    detected_language TEXT NOT NULL DEFAULT 'UNKNOWN',
    primary_genre TEXT NOT NULL DEFAULT 'UNKNOWN',
    detection_confidence REAL NOT NULL DEFAULT 0,
    match_classification TEXT NOT NULL DEFAULT 'NEWLY_DETECTED',
    appearance_count INTEGER NOT NULL DEFAULT 1,
    total_visible_duration_ms BIGINT NOT NULL DEFAULT 0,
    first_seen_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL,
    UNIQUE(user_id, device_key, content_fingerprint)
);

CREATE TABLE IF NOT EXISTS daily_stats (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    date_iso DATE NOT NULL,
    total_transitions INTEGER NOT NULL DEFAULT 0,
    recognized_videos INTEGER NOT NULL DEFAULT 0,
    repeated_appearances INTEGER NOT NULL DEFAULT 0,
    total_duration_ms BIGINT NOT NULL DEFAULT 0,
    tracking_gaps_count INTEGER NOT NULL DEFAULT 0,
    UNIQUE(user_id, date_iso)
);

CREATE TABLE IF NOT EXISTS monthly_recaps (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    year_month TEXT NOT NULL, -- YYYY-MM
    payload JSONB NOT NULL,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, year_month)
);

CREATE TABLE IF NOT EXISTS annual_recaps (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    year INTEGER NOT NULL,
    payload JSONB NOT NULL,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, year)
);

CREATE TABLE IF NOT EXISTS consent_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    permission_type TEXT NOT NULL,
    granted BOOLEAN NOT NULL,
    disclosure_version TEXT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS public_recap_shares (
    share_slug TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    recap_type TEXT NOT NULL, -- 'MONTHLY' | 'ANNUAL'
    summary_payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable Row Level Security on every table
ALTER TABLE profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE tracking_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE recognized_reels ENABLE ROW LEVEL SECURITY;
ALTER TABLE daily_stats ENABLE ROW LEVEL SECURITY;
ALTER TABLE monthly_recaps ENABLE ROW LEVEL SECURITY;
ALTER TABLE annual_recaps ENABLE ROW LEVEL SECURITY;
ALTER TABLE consent_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE public_recap_shares ENABLE ROW LEVEL SECURITY;

-- Owner-only RLS policies
CREATE POLICY "Users own profiles" ON profiles FOR ALL USING (auth.uid() = id) WITH CHECK (auth.uid() = id);
CREATE POLICY "Users own devices" ON devices FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own sessions" ON tracking_sessions FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own reels" ON recognized_reels FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own daily_stats" ON daily_stats FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own monthly_recaps" ON monthly_recaps FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own annual_recaps" ON annual_recaps FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users own consent_records" ON consent_records FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Users manage own shares" ON public_recap_shares FOR ALL USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "Public read shared recaps" ON public_recap_shares FOR SELECT USING (TRUE);
