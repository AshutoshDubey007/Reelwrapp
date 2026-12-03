# Architectural Decisions Log — ReelWrapped

## ADR-001: Structural & Configurable Accessibility Signatures Instead of Hardcoded Instagram IDs
- **Context**: Instagram (`com.instagram.android`) obfuscates or rotates `viewIdResourceName` values across updates, and inventing IDs violates engineering rules.
- **Decision**: Implement `ReelsSignatureConfig` with structural UI tree heuristics and an on-device **Accessibility UI Tree Inspector** in the PoC tab so real signatures can be captured from a physical device.

## ADR-002: Removal of MediaProjection, Screenshots, and AudioPlaybackCapture
- **Context**: Updated product & privacy requirements prohibit all screen sharing, screen recording, screenshots, `AudioPlaybackCapture`, and microphone recording.
- **Decision**: Removed `ContentCaptureService`, `VisualFingerprintEngine`, `OcrProcessor`, `AudioPlaybackCaptureProbe`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `RECORD_AUDIO`, and ML Kit OCR dependencies. All content intelligence now runs strictly on `AccessibilityService` metadata.
- **Consequences**: Minimal battery consumption, zero repeated screen-capture consent prompts, and honest reporting (`PROBABLE_METADATA_MATCH` vs `EXACT_REEL_ID_MATCH`, `UNKNOWN` when metadata is absent).

## ADR-003: Multilingual Metadata NLP (English, Hindi, Hinglish)
- **Context**: Indian and global Reels consumers frequently encounter captions and hashtags in English, Hindi (Devanagari), and Hinglish.
- **Decision**: `GenreClassifier` and `MetadataExtractor` support English, Devanagari Hindi, and Romanized Hinglish tokens with weighted signal scoring and an honest `UNKNOWN` fallback.
