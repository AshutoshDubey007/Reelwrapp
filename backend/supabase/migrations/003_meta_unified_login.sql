-- WrappiZ / ReelWrapped: Meta Unified Login (Facebook Login for Business) Integration
-- Stores OAuth state hashes for replay protection and AES-256-GCM encrypted OAuth tokens server-side ONLY.
-- Never exposes Meta App Secrets or Instagram access tokens to anon/authenticated clients.

ALTER TABLE instagram_profiles
    ADD COLUMN IF NOT EXISTS ig_account_id TEXT,
    ADD COLUMN IF NOT EXISTS oauth_provider TEXT,
    ADD COLUMN IF NOT EXISTS oauth_connected_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS token_status TEXT NOT NULL DEFAULT 'NONE';

-- One Instagram Business/Creator account ID per WrappiZ user (when user_id is present)
CREATE UNIQUE INDEX IF NOT EXISTS uq_instagram_profiles_user_ig_id
    ON instagram_profiles (user_id, ig_account_id)
    WHERE ig_account_id IS NOT NULL;

-- Single-use OAuth state table for CSRF & replay protection
CREATE TABLE IF NOT EXISTS meta_oauth_states (
    state_hash TEXT PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    device_key TEXT,
    app_redirect_uri TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_meta_oauth_states_expires_at
    ON meta_oauth_states (expires_at);

ALTER TABLE meta_oauth_states ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE meta_oauth_states FROM anon, authenticated;

-- Server-only encrypted OAuth connection & token storage
CREATE TABLE IF NOT EXISTS instagram_oauth_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    instagram_profile_id UUID REFERENCES instagram_profiles(id) ON DELETE CASCADE,
    device_key TEXT,
    ig_account_id TEXT NOT NULL,
    ig_username TEXT NOT NULL,
    oauth_provider TEXT NOT NULL DEFAULT 'META_UNIFIED_LOGIN',
    permissions TEXT[] NOT NULL DEFAULT ARRAY['instagram_basic'],
    token_ciphertext TEXT NOT NULL,
    token_iv TEXT NOT NULL,
    token_type TEXT NOT NULL DEFAULT 'bearer',
    token_expires_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_oauth_conn_user_ig
    ON instagram_oauth_connections (user_id, ig_account_id)
    WHERE user_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_oauth_conn_device_ig
    ON instagram_oauth_connections (device_key, ig_account_id)
    WHERE user_id IS NULL AND device_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_oauth_conn_profile_id
    ON instagram_oauth_connections (instagram_profile_id);

-- Strict RLS lock-down: NO policies for anon or authenticated so client keys can never select or leak tokens
ALTER TABLE instagram_oauth_connections ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE instagram_oauth_connections FROM anon, authenticated;
