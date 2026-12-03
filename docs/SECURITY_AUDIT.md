# Security & Privacy Audit — ReelWrapped

**Audit Date**: 2026-12-03

## 1. Data Collection & Permission Minimization
- **No Screen/Audio Capture**: Zero `MediaProjection`, screenshots, `AudioPlaybackCapture`, or microphone permissions exist in `AndroidManifest.xml` or `build.gradle.kts`.
- **Package-Scoped Accessibility**: `accessibility_service_config.xml` restricts events to `android:packageNames="com.instagram.android"` and sets `android:isAccessibilityTool="false"`.
- **DM & Password Exclusion**: `TrackingCoordinator` and `ReelsAccessibilityService` explicitly skip metadata extraction and UI dump logging whenever `TrackingState.DIRECT_MESSAGES` is detected.
- **No Backup Leakage**: `android:allowBackup="false"` prevents unencrypted ADB/cloud backups of local Room databases.

## 2. Backend & Cloud Security (`backend/`)
- **Row Level Security (RLS)**: Enabled on all 9 tables in `001_initial_schema.sql` (`auth.uid() = user_id`), except public read-only `public_recap_shares` by `share_slug`.
- **Input Validation**: All sync payloads are validated with `zod` (`SyncPayloadSchema`), bounding array sizes and field lengths.
- **Rate Limiting**: In-memory per-IP rate limiter (60 req/min) in `server.ts`.
- **Security Headers**: `X-Content-Type-Options: nosniff` on API responses.
- **Secrets**: Zero hardcoded Supabase or keystore secrets; release signing reads from environment variables (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
