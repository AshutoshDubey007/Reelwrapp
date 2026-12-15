# Privacy & Data Flow Report — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified in MetadataExtractor, SponsoredContentDetector, TrackingCoordinator, CloudSyncWorker, InstagramExportImporter, AndroidManifest`)

---

## 1. Collected Metadata Inventory & End-to-End Lifecycle

| Data Field | Collection Method & Condition | Local Storage | Cloud Upload (`Opt-In Google Sync Only`) | Retention & Deletion | Consent Requirement |
|---|---|---|---|---|---|
| **Creator Username** | `MetadataExtractor` (`clips_author_username`, `@user`, `"reel by ..."`), IG `REEL_ACTIVE` only (`!isSponsored` -> organic; ads flagged) | Room `recognized_reels.creatorUsername` | Uploaded (`recognized_reels.creator_username`) only if `localOnlyMode = false` & Google signed in; **hidden by default on PNG/MP4 shares** (`excludeUsernamesOnShare = true`) | Retained locally until **Reset All Local Statistics** (`Profile`); cloud deleted via `DELETE /api/v1/account` | Prominent Disclosure + Checkbox + System Accessibility Settings |
| **Caption & Hashtags** | Visible non-comment subtree (`clips_caption_component` & fallback `text`), NFC normalized, `... more` stripped, max 360 chars | Room `recognized_reels.captionSnippet`, `hashtagsCsv` | **NOT uploaded** in `CloudSyncWorker.buildSupabaseReelRows` or `/api/v1/sync` payload (`Verified`)! Preserved inside local JSON export (`DataExportHelper`). | Same as above (local reset / JSON export only) | Same as above |
| **Audio Title & Artist** | Visible UI labels (`"Artist · Song"`, `"Original audio"`); excluded from driving semantic/keyword `MUSIC` bias | Room `recognized_reels.audioLabel`, `isOriginalAudio` | Uploaded (`audio_label`, `is_original_audio`) when opt-in Cloud Sync active | Same as above | Same as above |
| **Accessible Descriptions & Language** | Non-comment `contentDescription` (`len >= 6`, `!isUiNoise`), computed language token (`EN`/`HI`/`HINGLISH`/`HI_EN_MIXED`) | Ephemeral in `ReelMetadataSnapshot` (`detectedLanguage` stored in Room) | `detected_language` synced; raw `accessibleDescriptions` arrays **NOT stored** long-term | Same as above | Same as above |
| **Official Reel ID / URL** | Only when `instagram.com/reel/<id>` text/desc link is visibly exposed on screen | Room `recognized_reels.officialReelId` / `officialReelUrl` | `official_reel_id` synced (nullable; never uses private APIs) | Same as above | Same as above |
| **Content Fingerprint** | Client SHA-256 (`12`-byte hex digest of `id\|creator\|audio\|topTokens`) via `MetadataFingerprintEngine` | Room `recognized_reels.contentFingerprint` & `reel_appearances` | Uploaded for cross-sync idempotent deduplication | Same as above | Same as above |
| **Timestamps, Duration & Detection Confidence** | Accessibility event time + `SystemClock.elapsedRealtime()` active dwell + `GenreClassifier` score + `primaryGenre` | Room `tracking_sessions`, `daily_stats`, `reel_appearances`, `recognized_reels` | `daily_stats` + `recognized_reels` stats synced when signed in | Local reset / cloud delete (`/account/delete`) | Same as above |
| **User Consent Audit** | Explicit checkbox / system settings / notification prompt events | Room `consent_records` (`disclosureVersion = "2.0-metadata"`) | Schema table exists in Supabase (`001`); Android `CloudSyncWorker` does **not** upload `consent_records` | Wiped on local reset | Explicit action |

---

## 2. Privacy Exclusion Verification (**Verified from Code**)

1. **Direct Messages & Private Conversations**:
   - `ReelsStateMachine.classifyScreen()` routes `direct_inbox`, `direct_thread`, `direct_recycler`, `message_thread`, selected `direct_tab`, and `ask meta ai or search` immediately to `INSTAGRAM_DIRECT_MESSAGES` / `INSTAGRAM_CONVERSATION` (`REELS_INTERRUPTED` / `INSTAGRAM_NON_REELS`).
   - `ReelsAccessibilityService.shouldDetachOverlayImmediately()` detaches Scroll Island in `0 ms` on DM screens.
   - `TrackingCoordinator.kt:1582-1583,1684-1685` skips **all** debug `DUMP` logs and `accessibility_logs` Room writes on DMs.
   - `InstagramExportImporter` rejects sensitive ZIP paths (private messages/passwords) and surfaces `skippedSensitiveFilesCount`.
2. **Comment Threads & Editable User Inputs**:
   - `MetadataExtractor.flattenNonCommentVisibleNodes()` (`lines 92-110`) prunes entire comment subtrees (`comment_composer`, `comment_list`, `comments_sheet`, `row_comment`, etc.) so typed drafts & commenters' messages never enter captions or descriptions.
   - `ReelsAccessibilityService` debug log formatter filters `!it.isEditable` (`TrackingCoordinator:1596`).
3. **Passwords, Banking Apps & Non-Instagram Packages**:
   - `android:packageNames="com.instagram.android"` prevents OS delivery of non-Instagram UI trees; `ReelsAccessibilityService` drops any mismatching package before `rootInActiveWindow`.
   - Zero `MediaProjection`, zero `RECORD_AUDIO`, `android:allowAudioPlaybackCapture="false"`, zero `READ_EXTERNAL_STORAGE` / gallery access.
4. **Local-Only Guarantee**: `localOnlyMode = true` and `floatingCounterEnabled = false` by default (`TrackingPreferences`). Cloud sync runs strictly when user signs in with Google AND disables local-only mode.
5. **Minor Web Caveat (`Verified`)**: `web/src/app/terms/page.tsx` & `web/src/app/privacy/page.tsx` accurately describe metadata-only operation, though Android `ProfileScreen` displays local dialog copy rather than opening live hosted URLs.
