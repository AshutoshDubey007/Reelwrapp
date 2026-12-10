-- WrappiZ: Retire Instagram / Meta Unified Login OAuth (non-destructive)
-- Preserves all historical instagram_profiles, daily_stats, recognized_reels, tracking_sessions, and recaps.
-- Securely revokes and scrubs any previously encrypted Meta OAuth tokens and pending OAuth states.

UPDATE instagram_oauth_connections
SET
    token_ciphertext = 'REVOKED',
    token_iv = 'REVOKED',
    revoked_at = COALESCE(revoked_at, NOW()),
    updated_at = NOW()
WHERE revoked_at IS NULL
   OR token_ciphertext <> 'REVOKED'
   OR token_iv <> 'REVOKED';

UPDATE meta_oauth_states
SET
    consumed_at = COALESCE(consumed_at, NOW()),
    expires_at = LEAST(expires_at, NOW())
WHERE consumed_at IS NULL;

UPDATE instagram_profiles
SET
    token_status = 'REVOKED',
    oauth_provider = NULL,
    oauth_connected_at = NULL,
    updated_at = NOW()
WHERE token_status = 'CONNECTED'
   OR oauth_provider IS NOT NULL;

-- Combined daily stats view per WrappiZ user across both historical profile rows and unassigned rows (no double-counting).
CREATE OR REPLACE VIEW user_combined_daily_stats
WITH (security_invoker = true) AS
SELECT
    user_id,
    date_iso,
    SUM(total_transitions)::INTEGER AS total_transitions,
    SUM(recognized_videos)::INTEGER AS recognized_videos,
    SUM(repeated_appearances)::INTEGER AS repeated_appearances,
    SUM(total_duration_ms)::BIGINT AS total_duration_ms,
    SUM(tracking_gaps_count)::INTEGER AS tracking_gaps_count
FROM daily_stats
GROUP BY user_id, date_iso;
