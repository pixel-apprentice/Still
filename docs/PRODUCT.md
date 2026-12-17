# Still

A personal audio companion for drifting off, including waking again at night. No treatment claims, sleep measurement, accounts, servers, or analytics.

Night: one large action starts the favorite immediately. Pause/resume, stop, add ten minutes, or start fresh. Day: choose Objects, Tiny scenes, or Settle then shuffle; choose a bundled voice, silence after speech (4–16 seconds), duration (10–60 minutes), a final minute fade, and independently adjustable voice and soft air levels. Defaults: objects, 20 minutes, eight seconds, fade on, ambience off.

Investigated device TTS (variable installation and quality), Piper (dataset-specific licenses), and Kokoro (published Apache 2.0 weights). Use locally generated, normalized, edge-tapered Kokoro recordings, bundled completely offline. Four English voices. Slower, normal, and brisk speech settings process the voice separately; silence remains independent. Licensed future recordings can replace the same IDs and PCM format.

Native Compose UI, local preferences, Media3 foreground session, and an on-demand PCM mixer concatenate complete utterances with exact silence and original procedural soft air. One stream avoids overlapping players and independent clocks. Duration counts active playback; pauses freeze it. No closing announcement. Focus loss or noisy route pauses and requires explicit resume. Process death/reboot starts idle; dismissing the app ends the session.

Plan: curate and synthesize; build/test deterministic sequence and PCM core; wire media service and controls; build night/settings/library screens; emulator behavior tests and screenshot critique; refine; package APK and evidence. Physical device inspected only unless installation is explicitly requested.

Scenes and settling are experimental variations, not validated protocols. Missing a prompt or imagining nothing is fine.
