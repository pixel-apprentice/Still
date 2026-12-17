# Audio provenance

All 341 prompt texts, the settling introduction, and the preview script were authored for Still. No podcast, commercial meditation, stock ambience recording, or cloned user voice was copied. Generated recordings ship in full in the APK. There is no live inference or TTS engine dependency.

## Voices

- Mira: Kokoro v1.0 `af_heart`, English (US).
- Willow: Kokoro v1.0 `bf_emma`, English (GB).
- Both rendered at synthesis speed 0.88, 24 kHz mono PCM16, normalized toward RMS 0.085 with peak ceiling 0.65 and 8 ms edge tapers. A small safety margin protects consonants during trimming.
- Model publisher: hexgrad, [official model card](https://huggingface.co/hexgrad/Kokoro-82M). Weights published under Apache 2.0. Model card says training used permissive/non-copyrighted audio, including public domain, permissively licensed, and synthetic audio. This is publisher-provided provenance, not an independent audit of every training item or voice.
- The model card credits [Koniwa](https://github.com/koniwa/koniwa), CC BY 3.0, and [SIWIS](https://datashare.ed.ac.uk/handle/10283/2353), CC BY 4.0, as training sources. These recordings themselves are not bundled.
- Build-time renderer: [kokoro-onnx](https://github.com/thewh1teagle/kokoro-onnx), MIT; version 0.6.1. The ONNX model and voice pack are from its `model-files-v1.0` release. No model weights, ONNX runtime, phonemizer, or eSpeak executable ships in the app.
- Copies of the published notices/model card are in `app/src/main/assets/licenses/` and thus in the APK. Per-recording checksums and PCM measurements are in `docs/audio-audit.json`.

Build-input SHA-256: ONNX `7d5df8ecf7d4b1878015a32686053fd0eebe2bc377234608764cc0ef3636a6c5`; voices `bca610b8308e8d99f32e6fe4197e7ec01679264efed0cac9140fe9c29f1fbf7d`.

## Soft air

Original deterministic procedural soft noise is synthesized directly at each sample position from interpolated seeded noise. It does not use the previous 60-second audio loop. No sampled environmental audio. It has not been evaluated by listening.

## Investigation and limitations

Android device TTS was rejected for the essential path because engine installation, downloadable voices, offline status, pronunciation, and timbre vary by device. Piper was considered, but each voice has dataset-specific terms; Kokoro provides a clear published model license and two readily bundled choices. This choice is an architectural and licensing decision, not a listening-test victory over those alternatives.

These are synthetic voices. Programmatic normalization, edge checks, and successful decoding do not establish pleasantness or correct pronunciation. The recordings have not been evaluated by listening. Audition both previews before relying on a voice at bedtime. Recordings are rendered once, rather than opportunistically streamed or regenerated during a session.

## Replacement contract

Future licensed human or premium-generated recordings can replace `voices/<voice-id>/<prompt-id>.wav`: PCM signed 16-bit little-endian, mono, 24 kHz, complete utterance only, edge taper, consistent loudness. IDs must match `prompts.json`; no narration or silence scheduling belongs in the recording. Keep attribution and consent records alongside the asset pack. The app fails visibly on missing/malformed assets instead of silently switching voices.

## Elsewhere voices

Kristin (en_US-kristin-medium) and Cori (en_GB-cori-medium) were rendered locally using Piper 1.8.0 and the same models and synthesis settings as Elsewhere. Model cards identify LibriVox public-domain training datasets: https://huggingface.co/rhasspy/piper-voices/blob/main/en/en_US/kristin/medium/MODEL_CARD and https://huggingface.co/rhasspy/piper-voices/blob/main/en/en_GB/cori/medium/MODEL_CARD. Piper is GPL-3.0 and is a build-time tool only; no Piper engine or model weights ship in the APK. Clips were resampled to 24 kHz mono PCM, normalized to Still levels and edge tapered.
