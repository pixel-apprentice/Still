# Verification

Still is checked in layers; a passing build is not a listening test, and no claim is made about sleep outcomes.

## Automated checks

- `./gradlew :app:testDebugUnitTest` — JVM unit tests for sequence construction (category spacing, exclusions, exact post-utterance silences, fade), prompt-library integrity (stable IDs, a recording per prompt per voice), and WAV validation.
- `./gradlew :app:lintDebug` — Android lint.
- `./gradlew :app:assembleDebugAndroidTest` — builds the instrumented-test APK; run `PlaybackInstrumentedTest` on an emulator or device you control with `connectedAndroidTest`.
- `verifyBundledAudio` (runs before every build) fails if any prompt recording or the ambience asset is missing.

## Evidence boundaries

- Screenshots in `docs/screenshots/` are emulator captures of the real UI, not mockups.
- Audio measurements and checksums are in `docs/audio-audit.json`. These are signal checks (formats, levels), not listening tests: pronunciation and pleasantness have not been evaluated by ear, and the voice previews should be auditioned before bedtime use.
- Physical-device behavior (audio-focus interruptions, headphone/Bluetooth routes, OEM battery management) varies by device and is not established by emulator checks.
