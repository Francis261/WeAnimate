# Real AI Artist Benchmark Status

- **Status:** `BLOCKED_NO_LIVE_MODEL_ACCESS_IN_CONTAINER`
- **Live Model Requests Executed:** `0`
- **Live Vision Inspections Executed:** `0`
- **Last Updated:** `2026-12-29`

## Why Live Runs Are Blocked Here
- No live cloud LLM API keys (NVIDIA NIM / OpenRouter / Gemini direct) are configured in this container.
- No `FIREBASE_APPCHECK_DEBUG_TOKEN`, Android emulator, or ADB device is available in this container.

## What *Is* Verified Here
- Deterministic JVM/Robolectric tests exercise the real `AiAnimationDirector`, `AiAnimationPlanner`, `AiArtistNativeToolExecutor`, `AiArtistDirectorBridgeOps`, `MotionSmearEngine`, `AiRecoveryManager`, `AiVisualContextEngine`, and `CanvasRenderer`.
- See `To-Do.md` for exact unit test counts and the On-Device QA Checklist.

## How to Run Live Benchmarks Externally
1. Provide provider API keys in the external test environment.
2. Run:
   - `./gradlew :app:testDebugUnitTest --tests "com.example.LiveNvidiaParityTest" --console=plain`
   - `./gradlew :app:testDebugUnitTest --tests "com.example.LiveOpenRouterParityTest" --console=plain`
3. Inspect exported contact sheets & MP4 playback visually on real Android hardware.
