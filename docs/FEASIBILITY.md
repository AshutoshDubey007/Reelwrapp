# Technical Feasibility Report — ReelWrapped

Status Legend:
- **VERIFIED**: Observed working on a physical Android device with measured metrics.
- **PARTIALLY_WORKING**: Implemented and unit-tested; requires physical-device validation or calibration.
- **UNVERIFIED**: Not yet tested on a physical device.
- **PROHIBITED_BY_PRODUCT_SPEC**: Explicitly excluded (no MediaProjection, no screenshots, no AudioPlaybackCapture, no microphone recording).
- **POLICY_RISK**: Potentially restricted by Google Play Store policies.

| Capability | Status | Notes & Evidence |
|---|---|---|
| AccessibilityService monitoring `com.instagram.android` | **PARTIALLY_WORKING** | State machine & structural parser implemented and unit-tested. Exact Instagram `viewIdResourceName` and class hierarchies must be observed on a physical device using the built-in PoC UI Tree Inspector (do not invent IDs). |
| Reel transition & false-positive filtering | **PARTIALLY_WORKING** | State machine handles comments, likes, shares, profile visits, DMs, and debounce. Precision/recall to be measured across 100+ Reels on a physical device. |
| Official Instagram Reel ID / URL extraction | **UNVERIFIED / RARELY EXPOSED** | Not typically exposed in standard Reels feed Accessibility nodes unless a share/link view exposes it. `MetadataFingerprintEngine` distinguishes `EXACT_REEL_ID_MATCH` from `PROBABLE_METADATA_MATCH`. |
| Visual video / screen capture (`MediaProjection`) | **PROHIBITED_BY_PRODUCT_SPEC** | Intentionally removed. ReelWrapped never captures screens, video frames, or screenshots. |
| Audio playback / microphone capture | **PROHIBITED_BY_PRODUCT_SPEC** | Intentionally removed. Audio ranking relies solely on accessible audio metadata (`audioTitle`, `audioArtist`, `Original audio`). |
| Metadata fingerprinting & similarity matching | **PARTIALLY_WORKING** | Implemented and unit-tested (`MetadataFingerprintEngine`). Cannot identify Reels that expose zero creator/caption/audio/description metadata (`UNIDENTIFIED`). |
| Multilingual NLP genre classification (EN / HI / Hinglish) | **PARTIALLY_WORKING** | Implemented and unit-tested across 26 categories with `UNKNOWN` fallback. Real-world accuracy depends on Instagram metadata coverage on physical devices. |
| Google Play Accessibility API approval | **POLICY_RISK** | Google Play restricts `AccessibilityService` to disability tools or strictly approved use cases. `isAccessibilityTool="false"` is set. Play Store approval remains an unresolved feasibility gate. |
