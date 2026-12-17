# Still

A small native Android companion for falling asleep or returning to sleep with unrelated spoken images. Kotlin, Jetpack Compose, Media3. Android 8.0/API 26 or later; targets Android 16/API 36. No account, server, internet permission, analytics, microphone, or tracking.

## Run

Prerequisites: JDK 17 or newer (set `JAVA_HOME`) and the Android SDK 36 components. If Gradle cannot find the SDK, set `ANDROID_HOME` or put `sdk.dir=<path>` in `local.properties`.

```sh
./gradlew :app:assembleDebug   # Windows: .\gradlew.bat :app:assembleDebug
```

Or open the project in Android Studio and run the `app` configuration. All 1,364 voice recordings are included; soft air is generated offline. No Python, model download, paid service, API key, or device TTS setup is needed to build or use the app. Gradle downloads public dependencies on the first build; the app itself runs entirely offline.

Build output: `app/build/outputs/apk/debug/app-debug.apk` (debug-signed; not a Play release).

## Use

Tap **Begin drifting**. Default: objects, Mira, 20 minutes, eight seconds after each complete utterance, final-minute fade, ambience off. Lock the screen whenever you like.

In **Your session**, preview Mira and Willow, plus Kristin and Cori from Elsewhere, pick one of three modes, set 4–16 seconds of silence, 10–60 minutes, optional fade, and separate voice/soft-air levels. Settings save for the next session. Previewing a voice replaces any paused session. Use the searchable image library to exclude or restore prompts. During a session, **Leave this image out** excludes the current/recent image from later prompts.

**Pause** freezes the active-playback timer; **Resume** continues. **Stop** ends it. **+10 minutes** adds time, capped at two hours total (the last addition may be five minutes). **Start fresh** begins a new sequence with the saved favorite. Android media controls provide pause/resume, stop, and more time. Calls, competing audio, and noisy output-route changes pause playback; resume deliberately. Dismissing Still from recent apps ends the session. Process death/reboot never restores playing state.

Choose slower, normal, or brisk speech. Time-stretching is applied to voice recordings before scheduling, so the selected silence remains independent. Tiny scenes and settling are experimental variations, not validated protocols. Still makes no treatment or sleep-onset claims.

## Architecture

- `AudioCore.kt`: deterministic, category-aware sequence construction, exact utterance-completion spacing, sample-domain mixing and fade, WAV validation. Tests run on the JVM.
- `PlanDataSource.kt`: seekable PCM WAV stream generated on demand; no giant temporary session files and no separate ambience player.
- `PlaybackService.kt`: foreground MediaSessionService and ExoPlayer, native media controls, audio focus, route handling, cancellation generations, local asset loading off the main thread.
- `Library.kt`: stable prompt IDs and local preferences/exclusions/recent history.
- `MainActivity.kt`: restrained night screen, daytime settings, searchable library, credits. Scrollable layouts and accessibility labels; no custom continuous animations or brightness changes.

Extending a session reopens the same timeline at its current playback position. This can cause a brief rebuffer; the prompt sequence and remaining silence are preserved, and gain recovers gradually if the fade had begun. It never queues overlapping playback.

## Verification and evidence

See [docs/VERIFICATION.md](docs/VERIFICATION.md), [screenshots](docs/screenshots/), [product brief](docs/PRODUCT.md), and [audio provenance](docs/AUDIO-PROVENANCE.md). This project does not equate a build with a listening test or physical-device reliability.

Unit tests, lint, and the instrumented-test APK:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

Run the instrumented tests on an emulator or device you control, e.g. install both APKs with `adb install` and run `am instrument -w io.github.pixelapprentice.still.test/androidx.test.runner.AndroidJUnitRunner`.

## Audio authoring (optional)

The app consumes ordinary licensed PCM recordings. To regenerate this particular pack, create a project-local Python 3.11 environment and install `kokoro-onnx==0.6.1`, `numpy`, and `soundfile`, then run `tools/make_audio.py`. It downloads the model and voice pack into `.cache`, renders the two Kokoro voices, normalizes/tapers recordings, and writes `docs/audio-audit.json`. Kristin and Cori are rendered by `tools/render_elsewhere.py` (see [AUDIO-PROVENANCE.md](docs/AUDIO-PROVENANCE.md)). Existing files are retained; when editing prompt text, deliberately regenerate the corresponding recording in all four voice folders. `verifyBundledAudio` prevents building an incomplete asset pack. See [AUDIO-PROVENANCE.md](docs/AUDIO-PROVENANCE.md) for licenses and replacement requirements.

Voice previews: [Mira](app/src/main/assets/voices/af_heart/preview.wav) · [Willow](app/src/main/assets/voices/bf_emma/preview.wav).

Kristin and Cori use Elsewhere’s Piper voices, rendered locally for Still’s prompt library. Their source and licenses are in docs/AUDIO-PROVENANCE.md. The original Mira and Willow remain available.

## License

GPLv3 — see [LICENSE](LICENSE). If you distribute a modified version, GPLv3 requires you to publish its complete corresponding source under the same license. Third-party notices for the bundled voice models and tools are in `app/src/main/assets/licenses/` and [docs/AUDIO-PROVENANCE.md](docs/AUDIO-PROVENANCE.md); the Kokoro recordings remain under their Apache-2.0 notices.
