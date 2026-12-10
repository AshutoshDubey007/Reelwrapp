# Technical Feasibility Report — WrappiZ

Status Legend:
- **VERIFIED**: Observed working on a physical Android device with measured metrics.
- **PARTIALLY_WORKING**: Implemented and unit-tested; requires physical-device validation or calibration.
- **UNVERIFIED**: Not yet tested on a physical device.
- **RETIRED_BY_PRODUCT_DIRECTION**: Intentionally disabled/removed from active user flows while keeping schemas non-destructive.
- **PROHIBITED_BY_PRODUCT_SPEC**: Explicitly excluded (no `MediaProjection`, no screenshots, no `AudioPlaybackCapture`, no microphone recording).
- **POLICY_RISK / EXTERNAL_GATE**: Restricted or requires external review/approval (Google Play Accessibility API, banking/payment app SDKs).

| Capability | Status | Notes & Evidence |
|---|---|---|
| AccessibilityService monitoring `com.instagram.android` | **PARTIALLY_WORKING** | Hardened state machine, early non-IG bailout, `350ms` overlay foreground watchdog, horizontal swipe guard, and `ReelsSignatureConfig`. Needs physical-device validation on latest Instagram builds. |
| Reel transition & false-positive filtering | **PARTIALLY_WORKING** | Pending-swipe confirmation + `fromIndex == toIndex` initial calibration rejects cancelled swipes & Home Feed `scrubber`; creator profiles pushed onto Reels tab are excluded. 100-Reel physical-device precision/recall audit pending device connection. |
| Combined counting across Instagram account switches | **PARTIALLY_WORKING** | Removed Instagram account resolution from the critical path so Watch 20 (Acct A) + Watch 30 (Acct B) = 50 total without session resets, while historical profile rows remain preserved without double-counting (`WrappizRegressionSuiteTest`, `005` migration). |
| Instagram Login / Meta Unified Login / Meta App Review | **RETIRED_BY_PRODUCT_DIRECTION** | No longer required or used. Client OAuth flows & Edge Function `start`/`callback` disabled (`410`/retired); non-destructive migration `005` scrubs stored tokens and preserves historical data. Google Sign-In is the sole auth method. |
| Official Instagram Reel ID / URL extraction | **UNVERIFIED / RARELY EXPOSED** | Not typically exposed in standard Reels feed Accessibility nodes unless a share/link view exposes it. `MetadataFingerprintEngine` distinguishes `EXACT_REEL_ID_MATCH` from `PROBABLE_METADATA_MATCH`. |
| Visual video / screen capture (`MediaProjection`) | **PROHIBITED_BY_PRODUCT_SPEC** | Intentionally prohibited and absent. WrappiZ never captures screens, video frames, or screenshots. |
| Audio playback / microphone capture | **PROHIBITED_BY_PRODUCT_SPEC** | Intentionally prohibited and absent. Audio ranking relies solely on accessible audio metadata. |
| Metadata fingerprinting & similarity matching | **PARTIALLY_WORKING** | Implemented and unit-tested (`MetadataFingerprintEngineTest`). Cannot identify Reels exposing zero creator/caption/audio metadata (`UNIDENTIFIED`). |
| Multilingual NLP genre classification (EN / HI / Hinglish) | **PARTIALLY_WORKING** | Implemented and unit-tested across 26 categories (`GenreClassifierTest`) with `UNKNOWN` fallback. |
| Payment / banking app compatibility (GPay, PhonePe, Paytm, IRCTC) | **UNVERIFIED / POLICY_GATE** | Removed `flagRetrieveInteractiveWindows`, bailed before `rootInActiveWindow` outside Instagram, and added `350ms` foreground watchdog overlay detach. Physical-device comparison against Play-installed BrainPal is pending. |
| Optional Instagram Archive Import (JSON / ZIP) | **PARTIALLY_WORKING / UNVERIFIED_ON_EXPORT** | Safe local parser (`InstagramExportImporter`) with ZIP traversal & bomb guards + full-scope deduplication. Standard Instagram exports rarely include passive Reels watch history. |
| Google Play Accessibility API approval | **POLICY_RISK / RELEASE_BLOCKER** | `isAccessibilityTool="false"` is set with prominent disclosure & affirmative consent (`OnboardingSheet`). Play Store review approval remains an unresolved external release blocker. |
