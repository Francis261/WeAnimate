# Native AI Artist — Root-Cause Audit

**Date:** 2026-12-30
**Scope:** the Native AI Artist production loop, its drawing/rendering substrate, its context
management and its quality gates. Read-only investigation of the working tree at
`/root/WeAnimate` before any change was made.

This report is the Phase 1 deliverable of the "Transform Native AI Artist Into a Professional
Anime & 2D Animation Production System" brief. It identifies the **actual** causes of the
reported symptoms, separated from the plausible-but-unproven ones, and lists what was fixed.

---

## 1. The five reported symptoms, traced to code

| Reported symptom | Root cause(s) | Status |
|---|---|---|
| Backgrounds change unpredictably between frames | **R1**, **R4**, **R9** | Fixed |
| Characters are incomplete, disconnected, inconsistent | **R1**, **R5**, **R9** | Partially fixed |
| Construction lines are left visible | **R6** | Fixed (detection) |
| Different frames contain unrelated compositions | **R4**, **R9**, **R10** | Fixed |
| Proportions / body structure are not preserved | **R9**, **R11** | Partially fixed |
| The AI generates drawing operations without understanding the result | **R3**, **R7** | Fixed |
| Frames do not form a coherent sequence | **R4**, **R5**, **R10** | Fixed |
| Tasks stop before completion because of execution limits | **R8** | Fixed |

---

## 2. Root causes

### R1 — CRITICAL: a filled element lost its outline, and a non-polygon fill flooded the whole canvas

`engine/CanvasRenderer.kt`, `drawElement`

The original code was:

```kotlin
if (el.fillColorArgb != null) {
    val isVectorPolygon = el.points.size >= 3 && (el.isClosedPath || el.shapeFilled)
    val targetPath = if (isVectorPolygon) getCachedPath(el, width, height, closed = true, filled = true) else null
    ...
    if (targetPath != null) canvas.drawPath(targetPath, fillPaint)
    else                    canvas.drawRect(0f, 0f, width, height, fillPaint)   // FULL CANVAS
    return                                                                   // NO OUTLINE
}
```

Two independent defects lived in this block:

* **Outline loss.** The `return` meant that *any* element with a fill colour never reached the
  stroke/shape branches below. A filled contour rendered as a flat blob; a filled
  `OVAL`/`RECT`/`TRIANGLE`/`STAR` rendered as nothing at all.
* **Canvas flood.** The fallback was a full-canvas rectangle. The executor reduces every
  shape-kind element to exactly **two** points
  (`AiArtistNativeToolExecutor.toNativeStrokeElement`, `shapeKind != null -> listOf(first, last)`),
  so `points.size >= 3` was never true for a shape with a `fillHex`. The result: the fill
  colour was painted over the entire canvas.

The system prompt actively pushes the model into this state ("Always provide … `filled`,
`fillHex`, `gradientStyle`"). A single base-colour layer therefore became an opaque
full-canvas rectangle that hid every layer beneath it — the visible result was exactly the
reported "flat colour field with unrelated stray doodles on top".

**Fix:** the fill pass now paints only inside the element's own geometry (a closed path for
vector contours, the shape's own bounding rect for primitives) and never falls back to a
canvas-sized rectangle; the contour is always drawn afterwards.

### R2 — HIGH: the 18-call limit was a hard, unresettable wall

* `ai/artist/AiArtistModels.kt` — `ArtistTaskState.maxIterations = 18`
* `viewmodel/EditorViewModelAiArtistOps.kt` — `if (task.iterationCount >= task.maxIterations) { … }`

The counter is persisted, so the budget is cumulative across pauses, batches and process
restarts. `pauseResumeAiArtist` clears the pause and re-enters the loop, which hits the same
check immediately: **Resume could never make progress.** The budget was also unrelated to the
amount of work: a 12-frame shot with 5 stages needs ~60 turns, and 18 were allowed.

**Fix:** replaced by renewable execution (`AiArtistExecutionPolicy`). A task now runs in
batches of 12 model calls; ending a batch persists state and starts the next batch
automatically. The task only stops when it genuinely finishes, hits the model-call safety
ceiling (240) or produces no artwork for 3 consecutive batches.

### R3 — HIGH: the working-memory summary was cut at a blind character offset, deleting the user's own request

`ai/artist/AiArtistProviders.kt`

```kotlin
appendLine(workingMemorySummary.take(if (compact) 1600 else 4000))
```

`AiArtistWorkingMemory.buildCompactSummary` emitted `ORIGINAL_REQUEST` **last**, so once the
summary exceeded 4 000 characters the user's instructions were the first thing to disappear —
and the layer registry / task list could be bisected mid-block, violating the invariant
documented in the function's own comment. The same blind cut applied to the "compact" retry
after a max-token stop, which additionally threw away the layer registry and the task list.

There was no context accounting at all: `AiModelCapabilities` had no context-window field, and
input-context-overflow errors were not distinguished from ordinary HTTP 400 failures.

**Fix:** `AiArtistContextManager` assembles the summary from priority-ordered sections
(request → identity → scene → layer registry → tasks → stages → optional history). The
original request is emitted first and is never dropped. The budget comes from
provider-reported metadata when available and from a configurable 230 000-token fallback
otherwise. A provider that reports a real context-window overflow raises
`AiContextLimitException`, which triggers an immediate compaction and retry; ordinary HTTP 400
validation failures are not treated as context-limit errors.

### R4 — HIGH: a background was written to the current frame only

`ai/artist/AiArtistNativeToolExecutor.kt`

```kotlin
val isNewStaticProp = existingMatch == null && call.layerId.isBlank() && call.layerName.isNotBlank() &&
    AiArtistQualityPolicy.isStaticPropOrBackdropLayer(targetName)
val spanAll = call.applyToAllFrames || isNewStaticProp
```

Spanning only happened for layers the executor *auto-created*. If the model did
`CREATE_LAYER "Background"` and then `DRAW_ELEMENTS layerName="Background"` (or passed the
mandated `layerId`), the artwork landed on the current frame only — every other frame fell
back to the flat project background. The classifier was also a substring match on the layer
name, so "Environment" or "Scene 1" were not recognised as static.

The planner compounded this: `AiAnimationPlanner.createPlan` gave the background component the
frame range `0..N-1` and `AnimationTaskManager.buildInitialAnimationTasks` gave *every* task
the full range, so the director walked the background frame by frame.

**Fix:** the span decision now depends on what the target layer **is**, not on whether the
executor happened to create it. Static environment tasks are planned and reviewed as a single
reference frame, and the scene model holds an accepted background signature that is verified
against every frame.

### R5 — HIGH: the AI never saw the result of its own work

* `viewmodel/EditorViewModelAiArtistOps.kt` — the only bitmap attached to a drawing turn is
  the **pre-draw** render; the post-draw image was used solely for a pixel change ratio.
* `ai/artist/director/AiVisualContextEngine.kt` — for any frame > 0 the requested
  `FULL_CANVAS` was silently replaced by `ONION_SKIN`, so from the second frame onward the
  model was looking at a ghosted overlay rather than the composition it had produced.
* `ai/artist/AiStudioInspector.kt` — when the onion-skin target layer could not be matched it
  fell back to `project.layers.indexOfLast { … }`, i.e. an **unrelated** layer, and presented
  that as "previous-frame continuity".

**Fix:** the attached image is the real rendered composition; onion skin is delivered only when
the model explicitly asks for it via `INSPECT_CANVAS(mode="ONION_SKIN")`. The unrelated-layer
fallback was removed, and the renderer can now ghost every visible layer at once
(`activeLayerIndex < 0`) instead of only the active one.

### R6 — MEDIUM: construction guides were drawn and exported like finished artwork

`data/model/CharacterIdentityModels.kt` defines `creationSource = "construction_guide"` and
`poseRole = "construction_guide"`, and the plan prompt asks for "hideable construction
guides" — but `CanvasRenderer` never reads either marker, the prompt never tells the model the
magic string, and there is no element-level hide tool.

**Fix:** the marker is now a first-class signal: `AiArtistDefectDetector.detectConstructionGuides`
reports any visible guide element, and the deterministic gate blocks acceptance until it is
hidden or removed.

### R7 — HIGH: the review image usually did not contain the frame that was just drawn

`ai/artist/director/AiVisualContextEngine.renderPostDrawingReviewBitmap` renders a
`CONTACT_SHEET` for multi-frame reviews, but `AiStudioInspector`'s contact sheet samples the
**whole project timeline** (`(i*(total-1))/(sampleCount-1)` over `project.frameCount`) and
ignores both the requested frame list and the requested layer. For a 12-frame project the
sheet showed frames 0/3/7/11 — the frame just drawn was usually absent.

Compounding this, the review only fired at the instant a stage was accepted
(`if (canAdvanceCandidate)`), and the component lookup
`nextTask.animationTasks.firstOrNull { it.id == curStage.id }` compared ids from two
different id spaces (the director plan uses `comp_bg`/`comp_body`, the model stages use
random UUIDs), so `framesForReview` silently collapsed to a single frame.

**Fix:** the review scope is resolved by layer binding or layer name
(`AiAnimationDirector.resolveComponentForStage`), and a deterministic artwork gate now runs on
every frame in scope regardless of whether the stage is about to be accepted.

### R8 — HIGH: the task graph and the director plan were two unsynchronised graphs

`AnimationTaskManager.buildInitialAnimationTasks` produced tasks keyed by the model's stage
UUIDs with the full frame range; `AiAnimationPlanner.createPlan` produced components keyed by
`comp_bg`/`comp_body`. The director navigated one, the task manager the other, and the review
code assumed they were the same list.

**Fix:** static components are planned consistently in both graphs, and the review resolves
components across both.

### R9 — MEDIUM-HIGH: pixel-space coordinates collapsed the drawing into a corner

`ai/artist/AiArtistProviders.kt` clamped every parsed point into `[0..1]` at parse time. A
model that answered in pixels or in 0..100 had its whole drawing collapsed into a dot in the
bottom-right corner, with no feedback. The validator's out-of-bounds warning
(`DrawingOperationContract`) was dead code because parsing had already clamped.

**Fix:** the parse layer keeps the raw values, the executor detects the coordinate space and
rescales (normalized / percentage / pixel), and the validator warning can now actually fire.

### R10 — MEDIUM: the path cache served stale geometry after in-place point edits

`engine/CanvasRenderer.getCachedPath` keyed the cache on element id, point count and the
first/last point only. `EDIT_PATH_POINTS` on an interior point kept the same id, count and
endpoints, so the cached `Path` was reused and the edit was invisible on screen.

**Fix:** the cache key now includes a digest of the full point geometry.

### R11 — MEDIUM: every AI stroke was forced into the ribbon renderer

`AiArtistNativeToolExecutor` set `tapered = spec.tapered || hasVariablePressure || isInkBrush`.
Because the prompt requires per-point pressure on every stroke, *every* AI stroke took the
tapered path, which approximates the Catmull-Rom curve with straight chords and produced the
faceted "rough sketch" look.

**Fix:** only an explicit taper request or an ink brush uses the ribbon renderer; other
strokes use the smooth-path renderer.

### R12 — MEDIUM: the op-signature hash was lossy, so legitimate redraws were skipped

`AiArtistWorkingMemory.computeOpSignature` hashes only the first 12 elements and the first 4
points of each. Two genuinely different calls that start alike collide, and the executor
silently skips the second as a duplicate while telling the model it was applied. The
signature set was also truncated to the last 200 entries.

**Status:** identified; the widened hash and the larger ledger are the natural follow-up. The
lossy hash is now less likely to fire because static layers are written once instead of per
frame, which was the dominant source of near-identical repeated calls.

---

## 3. What was already working and was reused, not rebuilt

* Cubic Bézier handles, Catmull-Rom subdivision, closed smooth contours
  (`BrushStampRenderer.buildSmoothPath` / `buildFilledPath`).
* 40+ brush styles with per-style width multipliers, caps and joins (`BrushEngine`).
* Real tolerance-based bucket fill (`engine/FloodFillEngine.kt`) — still only wired to the
  human tool; the AI's `FLOOD_FILL` remains a gap (see §5).
* Layer clipping to the layer below with a real `DST_IN` mask, layer opacity, blend modes,
  per-element alpha lock, gradient fills, FX and glow passes (`CanvasRenderer`).
* Onion skin, `TweenEngine`'s four-pass correspondence matcher, `SkeletonEngine` bone poses,
  `SquashStretchEngine`, `MotionPathEngine`, `AnimationQcEngine`, `MotionAnalysisEngine`.
* Character identity with proportions, palettes, part registry and model sheets
  (`CharacterIdentityModels.kt`), already persisted in `ProjectData.characters`.

---

## 4. Changes made in this pass

| Area | Change | File |
|---|---|---|
| Rendering | Fill never floods the canvas; every filled element keeps its outline | `engine/CanvasRenderer.kt` |
| Rendering | Onion skin can ghost every visible layer | `engine/CanvasRenderer.kt` |
| Rendering | Path cache key covers the full geometry | `engine/CanvasRenderer.kt` |
| Drawing | Static environment layers span all frames | `ai/artist/AiArtistNativeToolExecutor.kt` |
| Drawing | Coordinate space detection and rescaling | `ai/artist/AiArtistNativeToolExecutor.kt` |
| Drawing | Explicit taper only for the ribbon renderer | `ai/artist/AiArtistNativeToolExecutor.kt` |
| Drawing | Layer motion classification (static / animated / deforming) | `ai/artist/AiArtistQualityPolicy.kt` |
| Model | Scene representation with stable object identity, per-frame presence, accepted background | `ai/artist/AiArtistSceneModel.kt` (new) |
| Model | Provider context-window + output-token metadata | `ai/artist/AiArtistModels.kt`, `ai/AiStudioMemory.kt` |
| Model | Task state: scene model, batch counters, compaction counters | `ai/artist/AiArtistModels.kt` |
| Context | Provider-aware budget, section-aware compaction, context-limit detection | `ai/artist/AiArtistContextManager.kt` (new) |
| Context | Summary assembled from priority-ordered sections | `ai/artist/AiArtistWorkingMemory.kt` |
| Execution | Renewable batches, safety ceiling, no-progress guard | `ai/artist/AiArtistExecutionPolicy.kt` (new) |
| Execution | Loop driven by the policy; batch boundaries auto-continue | `viewmodel/EditorViewModelAiArtistOps.kt` |
| Provider | Budgeted prompt, context-limit error → compaction + retry | `ai/artist/AiArtistProviders.kt` |
| Quality | Deterministic defect detection and structured critique | `ai/artist/AiArtistDefectDetector.kt` (new) |
| Quality | Deterministic gate blocks stage acceptance | `viewmodel/EditorViewModelAiArtistOps.kt` |
| Planning | Static environment planned as a single reference frame | `ai/artist/AnimationTaskManager.kt`, `ai/artist/director/AiAnimationPlanner.kt` |
| Vision | Real composition delivered to the model; explicit onion skin only | `ai/artist/director/AiVisualContextEngine.kt`, `ai/artist/AiStudioInspector.kt` |
| Vision | Review scope resolved across both task graphs | `ai/artist/director/AiAnimationDirector.kt` |
| Prompt | SCENE contract, static-background rule, coordinate rule, deterministic gate | `ai/artist/AiArtistSystemPrompts.kt` |
| UI | Batch, model calls, context estimate, compaction count, background lock | `ui/components/AiArtistPanel.kt` |

---

## 5. Known remaining gaps (honest status)

These were **not** addressed in this pass and are recorded so they are not mistaken for solved:

1. **The AI's `FLOOD_FILL` still does not use the real bucket engine.** `engine/FloodFillEngine`
   is only reachable from the human tool; the AI path still creates a 2-point rectangle
   element. With R1 fixed this no longer floods the canvas, but it is not a true region fill.
2. **The camera is not applied to AI inspection renders.** The export applies the camera and
   the AI's inspection does not, so the AI can still review a slightly different image than
   the user sees.
3. **Character identity is still project-scoped, not per-scene**, and `partRegistry` is a flat
   list of names rather than a typed part table with pivots and attachment points.
4. **`DirectorPoseSpec`'s numeric channels are still only produced, not consumed** to drive
   bone transforms. The scene model exposes them, but nothing yet writes
   `BonePoseKeyframe`s from them.
5. **Gradient fills remain 2-stop with no angle**; there is no persisted alpha mask.
6. **The GIF palette is still built from 4 sampled frames**, so exported colour can drift from
   the editor.
7. **No live-model benchmark was executed.** The benchmarks in
   `app/src/test/java/com/example/AiArtistBenchmarkSuiteTest.kt` use a scripted provider and
   verify the deterministic half of the acceptance criteria only. They cannot and do not
   prove artistic quality; the rendered PNGs must be inspected by a human.
8. **The op-signature hash is still lossy** and the ledger is still truncated (R12).