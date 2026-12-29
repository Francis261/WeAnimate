# Real AI Artist Benchmark Directory

**Status:** `BLOCKED_NO_LIVE_MODEL_ACCESS_IN_CONTAINER`

This directory is reserved strictly for **real LLM/vision-driven** Native AI Artist outputs (not procedural builders or fixtures).

## Why Live AI Model Benchmarks Were Not Executed Here
1. **Firebase AI Logic (`Firebase.ai`):** Firebase is now provisioned (`deft-gearbox-487419-i1`, `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` generated, Firestore rules deployed), **however** `Firebase.ai` requires Google Play Services and a runtime `FIREBASE_APPCHECK_DEBUG_TOKEN` supplied by the streaming Android emulator or a physical device. This build container has **no Android emulator, no physical device, and no ADB**.
2. **External Providers (`OpenAI`, `Anthropic`, `OpenRouter`, `NVIDIA NIM`):** None of `OPENAI_API_KEY`, `ANTHROPIC_API_KEY`, `OPENROUTER_API_KEY`, `OPENROUTER_TEST_API_KEY`, `NVIDIA_API_KEY`, or `NVIDIA_TEST_API_KEY` are set in the container environment.

## Separation of Evidence
- **Real AI outputs:** None generated in this container (no fabricated screenshots or claimed passes).
- **Procedural / drawing-engine benchmarks:** Stored separately one level up in `app/build/reports/benchmarks/` (`benchmark_a_anime_warrior.png` through `benchmark_i_fall_sheet.png`, plus `procedural_metrics.json`).

## How to Run Real AI Artist Benchmarks
1. **On the Streaming Android Emulator / Device (Firebase AI Logic):**
   - Open WeAnimate (now configured with `deft-gearbox-487419-i1` + App Check).
   - Submit the brief in `benchmark_manifest.json` inside the AI Artist chat panel.
   - Verify multi-stage plan → batched `REGISTER_CHARACTER` / `DRAW_ELEMENTS` → visual inspection → targeted self-correction → `CREATE_MODEL_SHEET` → rigged `WALK` / `ATTACK` / `JUMP` / `TURN` / `FALL` playback.
   - Export PNGs and MP4/GIF/WebM animations into this folder.
2. **Via Opt-In Live JVM Parity Tests (External Keys):**
   - `OPENROUTER_TEST_API_KEY=... ./gradlew :app:testDebugUnitTest --tests com.example.LiveOpenRouterParityTest`
   - `NVIDIA_TEST_API_KEY=... ./gradlew :app:testDebugUnitTest --tests com.example.LiveNvidiaParityTest`
