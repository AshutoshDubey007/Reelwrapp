# Tasks & Priorities — ReelWrapped

## P0 — Phase 0 (Current)
- [x] Remove MediaProjection, screenshots, OCR, and AudioPlaybackCapture
- [x] Implement `MetadataFingerprintEngine` (exact ID vs probable metadata match vs unidentified)
- [x] Implement multilingual `GenreClassifier` (English, Hindi, Hinglish, 26 genres)
- [x] Implement `WrappedAnalyticsEngine` (Scroll DNA, Reel Personality, Audio Era, Algorithm Evolution)
- [x] Implement `RecapShareCardGenerator` (shareable PNG recap card with privacy toggle)
- [x] Run unit tests (`5/5` passed) & rebuild `app-debug.apk`
- [ ] Execute 100-Reel physical-device validation & calibrate Instagram UI signatures

## P1 — Phase 2 (After Phase 0 Validation)
- [ ] Refine multilingual NLP embeddings/similarity and WorkManager daily/monthly aggregation
- [ ] Add MP4 animated story export alongside PNG recap cards

## P2 — Phase 3 & 4 (Cloud & Web)
- [ ] Create `backend/` Supabase PostgreSQL migrations, RLS policies, and idempotent sync Edge Functions
- [ ] Create `web/` Next.js app (Landing, Auth, Dashboard, Monthly Recaps, Animated Annual Wrapped, Privacy/Terms)
