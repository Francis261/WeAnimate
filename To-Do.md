# WeAnimate — AI-Native Drawing & Animation Engineering Roadmap

> **Mission:** Evolve WeAnimate from an animation editor with AI-assisted drawing into a professional, AI-native 2D animation studio. The AI must work on the real editable document through native drawing and animation operations—not generate a flattened picture and crop, trace, or import it as a substitute for doing the work.
>
> **Audience:** The autonomous AI coding agent responsible for this repository. Treat this document as an engineering specification and execution plan, not as permission to rewrite working systems indiscriminately.

---

## 0. Non-negotiable engineering rules

1. **Inspect before changing.** Read the current implementation, callers, data models, persistence, renderer, UI and tests before editing any subsystem. File names in this document are starting points, not proof that implementation details have remained unchanged.
2. **Preserve existing projects.** Existing drawings, frames, layers, assets, animation timing, brush settings and saved projects must continue to load. Use versioned migrations and backward-compatible defaults.
3. **Native editable output is the default.** AI-created artwork should be native editable strokes, paths, shapes, text, fills, layers, symbols or rigged parts. Never silently substitute a flattened generated image for editable drawing.
4. **No destructive surprises.** Destructive edits to user-authored content require an explicit confirmation or a clearly reversible transaction. Preserve undo/redo.
5. **Make every operation observable.** The user should see what the agent is doing, what changed, which layer/frame is affected, and whether an action succeeded or failed.
6. **Do not fake capabilities.** Do not expose IK, bone weights, stroke-point editing, frame correspondence or other features in the UI or tool schema until they actually work and have tests.
7. **Keep the app usable on real Android hardware.** Avoid unbounded bitmaps, blocking the UI thread, excessive allocations, huge per-frame snapshots or heavyweight dependencies without measured justification.
8. **Test the whole workflow.** Unit tests alone are insufficient for drawing and animation. Include model, serialization, renderer, undo/redo, AI tool execution and end-to-end project tests.
9. **Do not break provider support.** The native artist pipeline should be available through every provider that claims to support it, with explicit capability reporting and a documented fallback—not a silent downgrade to a different workflow.
10. **Work incrementally.** Complete one vertical slice, verify it, then continue. Keep the project buildable after each meaningful milestone.

## 1. Existing foundation to preserve and extend

The previous code inspection found these relevant starting points. Re-open them before implementation and trace their actual call graph:

- `app/src/main/java/com/example/ai/artist/AiArtistSystemPrompts.kt` — AI artist instructions.
- `app/src/main/java/com/example/ai/artist/AiArtistNativeToolExecutor.kt` — native artist tool execution, including drawing and edits.
- `app/src/main/java/com/example/ai/artist/AiArtistExtendedToolOps.kt` — extended drawing, animation, rig and studio operations.
- `app/src/main/java/com/example/ai/artist/AiArtistModels.kt` — artist task, tool and response models.
- `app/src/main/java/com/example/ai/artist/AiStudioInspector.kt` — canvas/layer/region visual inspection.
- `app/src/main/java/com/example/ai/artist/AiArtistWorkingMemory.kt` — agent working memory.
- `app/src/main/java/com/example/ai/artist/AiArtistProviders.kt` — provider request/response integration.
- `app/src/main/java/com/example/engine/CanvasRenderer.kt` — canvas rendering.
- `app/src/main/java/com/example/engine/BrushEngine.kt` — brush rendering.
- `app/src/main/java/com/example/engine/TweenEngine.kt` — current in-between generation.
- `app/src/main/java/com/example/data/model/AnimationModels.kt` — drawing and animation data types.
- `app/src/main/java/com/example/viewmodel/EditorViewModelAiArtistOps.kt` — editor/AI artist operations.

The inspected implementation already includes native `StrokeElement` drawing, many brush styles, canvas inspection, multi-stage artist tasks, frames/layers, onion skin, keyframes, camera keyframes, basic pivot-based rigging and tweening. Extend these capabilities rather than duplicating them.

**Important observed limitations to verify against current code before fixing:**
- `TweenEngine` currently matches elements by list index when counts match; when counts differ, it shifts copies of the start-frame elements. This is not robust semantic correspondence.
- The current rig path configures a layer pivot/joint and swing/baked swing; this is not a full hierarchical skeleton with weighted deformation and inverse kinematics.
- Native `DRAW_ELEMENTS` inserts a batch of converted native elements. The UX should support observable, paced, individual drawing operations.
- The inspected autonomous entry point appeared to route non-Firebase-Gemini providers through a regular chat drawing path rather than the complete native artist loop. Trace current routing and make capability differences explicit.

---

# Phase A — Make native AI drawing reliable and professional

## A1. Establish a documented drawing-operation contract

Create or refine a typed, versioned native drawing tool API. The agent must have precise, bounded operations rather than relying on vague natural-language instructions.

Required operation families:

- Canvas: inspect canvas, inspect region, inspect layer, read selection, read document metadata.
- Drawing: draw stroke/path, draw shape, create fill, add text, choose brush, set color/opacity/width.
- Editing: select elements, reshape points, transform, recolor, reorder, duplicate, group, ungroup, delete.
- Organization: create/rename/reorder layers, set visibility/lock/opacity/blend mode, assign semantic roles.
- Animation: create frame, duplicate frame, set exposure/hold, set keyframe, set tag, create clip, inspect playback.
- Safety: preview change, commit transaction, undo transaction, request confirmation.

Every operation should have:
- A stable tool name and schema version.
- Explicit coordinate space and units.
- Target document, layer, frame and element IDs where applicable.
- Validation for finite coordinates, valid ranges, missing targets and oversized payloads.
- A structured result: success/failure, affected IDs, actual changes, warnings and next useful inspection.
- An idempotency/operation ID to prevent accidental duplicate execution after retries.
- Cancellation support for long tasks.

Do not let the model invent internal IDs. Return IDs from successful operations and require subsequent operations to reference those IDs.

## A2. Stream the drawing process stroke by stroke

Implement a progressive execution mode so users can watch the AI draw on the real canvas.

**Expected experience example:** User asks, “Draw a full-body Viking warrior holding a double-headed axe.” The agent:
1. Creates named layers: `Rough Construction`, `Line Art`, `Armor`, `Cloth`, `Axe`, `Shadows`.
2. Draws the gesture and large silhouette first.
3. Inspects the composition.
4. Draws head, torso, arms, legs and weapon as separately identifiable native elements.
5. Adds details and color.
6. Inspects the result and corrects proportion or overlap problems.

Requirements:
- Support one-operation-at-a-time execution and configurable pacing.
- Render each committed operation promptly without blocking the UI thread.
- Show a subtle live activity indicator and current action/layer/frame.
- Allow pause, resume, cancel and user takeover.
- Batch only when batching is explicitly requested or improves performance without hiding meaningful progress.
- Keep a task transaction so cancellation and undo do not leave half-corrupted documents.
- Avoid artificial delays as a substitute for actual incremental operations.

## A3. Add robust stroke and path editing

The agent must be able to refine existing work without deleting and redrawing everything.

Implement:
- Stable point/control-point IDs or another robust point-addressing strategy.
- Insert, delete and move control points.
- Reshape a path while preserving style and identity.
- Smooth, simplify and reduce noisy points with tolerance controls.
- Change pressure/taper profile.
- Split and join paths.
- Transform selected points or a path segment.
- Preserve brush, color, opacity, fill, gradient, texture and semantic metadata during edits.

**Example:** “The Viking's beard is too wide near the jaw. Narrow only the lower-right contour.” The agent should inspect/select the beard path, adjust only the relevant control points, preview, and commit. It must not redraw the entire head.

Add tests for path continuity, point order, pressure preservation, undo/redo and serialization.

## A4. Canvas annotations and pinned instructions

Add user-authored notes pinned to a canvas location or selected object.

Example note: “Keep the axe head behind the right shoulder. Do not change the helmet silhouette.”

Requirements:
- Notes have stable IDs, text, normalized canvas position and optional target layer/element IDs.
- Notes can be created, edited, resolved and deleted by the user.
- The AI inspection context includes relevant visible notes and their targets.
- The AI must acknowledge applicable constraints in its plan.
- Resolved notes remain in history if useful, but do not continue acting as active constraints.
- Notes must not be mistaken for artwork.

## A5. Reliable editing transactions and undo

Group related AI operations into named transactions, e.g. “Refine Viking helmet” or “Create walk-cycle key poses.”

Requirements:
- Preview/commit/rollback support.
- Undo one operation or one named AI transaction.
- Preserve user edits made after an AI operation; do not roll back unrelated work.
- Detect document changes between inspection and commit. If the target changed, re-inspect instead of applying stale coordinates.
- Show a concise change summary and affected layers/frames.
- Ask confirmation before destructive changes to user-authored elements, deleting layers, replacing frames or large-area erasing.

**Acceptance example:** Cancel an AI drawing halfway through. The project remains valid, prior user artwork is untouched, and the user can undo the AI transaction cleanly.

---

# Phase B — Build a real skeletal animation system

## B1. Introduce a hierarchical skeleton data model

Do not model a skeleton as only a layer pivot or a list of unrelated angles.

Create persistent, versioned data structures for:
- Skeleton ID and name.
- Bone ID and name.
- Parent bone ID and ordered child IDs.
- Rest-pose transform.
- Local position, rotation and length.
- Joint constraints and rotation limits.
- Optional IK target and pole-vector references.
- Bound artwork/semantic part IDs.
- Bone display color, visibility and lock state.

Support a hierarchy such as:

```text
Root / Hips
├── Spine
│   ├── Chest
│   │   ├── Neck
│   │   │   └── Head
│   │   ├── LeftShoulder → LeftUpperArm → LeftForearm → LeftHand
│   │   └── RightShoulder → RightUpperArm → RightForearm → RightHand
├── LeftThigh → LeftShin → LeftFoot
└── RightThigh → RightShin → RightFoot
```

Requirements:
- Validate parent references and reject cycles.
- Store transforms in a clearly documented local coordinate system.
- Support rest pose, posed state and animation keyframes.
- Support skeleton editing, selection, visibility and locking in the UI.
- Keep skeleton data separate from the rendered pixels.
- Provide migration/default behavior for projects without rigs.

## B2. Bind artwork to bones with weights

Implement skinning/deformation so artwork follows a skeleton.

Requirements:
- Per-vertex or per-control-point bone influences, with normalized weights.
- Weight painting and erasing UI.
- Automatic initial weight generation as an assist, not an unquestionable result.
- Smooth influence falloff around joints.
- Preserve volume as much as practical around elbows and knees.
- Support rigid attachments for objects such as weapons, shields, helmets and props.
- Support unbound artwork that remains stationary.
- Visualize weights and influences.
- Validate that weights are finite, non-negative and normalized.

**Example:** A character's upper arm and forearm are separate semantic parts. Rotating the forearm bends at the elbow, while the shoulder remains stable. A shield attached to the left hand follows the hand transform without stretching.

Do not claim full skeletal deformation if the implementation only rotates whole layers around pivots.

## B3. Implement inverse kinematics (IK)

Implement a tested 2D IK solver, starting with two-bone chains.

Required:
- Two-bone IK for upper/lower arm and thigh/shin.
- Target position and optional pole vector to choose bend direction.
- Joint angle limits.
- Reach clamping for targets outside maximum chain length.
- Stable behavior near fully extended/folded poses.
- Optional end-effector rotation.
- Deterministic results for the same inputs.
- A UI target handle and a clear indication when the target is unreachable.

**Example:** The user drags the character's right hand to the axe handle. The IK solver adjusts upper arm and forearm while respecting elbow direction and joint limits. The torso should not unexpectedly move.

Then implement foot targets and planted-foot constraints for walk cycles.

## B4. Rigging and posing UI

Add an accessible rigging workspace:
- Bone creation, parenting, renaming and deletion.
- Joint handles and rotation limits.
- Weight-paint mode and influence visualization.
- IK target handles.
- Rest-pose reset.
- Bind/unbind artwork.
- Pose save/apply.
- Clear selected bone/chain feedback.

Make rig controls usable on touch screens and stylus devices. Avoid tiny handles and hidden gestures.

---

# Phase C — Make animation correspondence and motion intelligent

## C1. Replace index-only tween matching with semantic correspondence

This is a high-priority correctness fix.

The current inspected tween implementation matches elements by list index when counts match. List position is not identity: an element may be inserted, deleted or reordered. When counts differ, shifting start-frame artwork is not a real in-between solution.

Add stable semantic identities:
- Character/subject ID.
- Part ID (e.g. `viking.left_forearm`).
- Element/shape identity.
- Parent/attachment relationship.
- Optional correspondence group.
- Pose/role metadata (key, breakdown, in-between).

**Example:**
- Frame 1: `viking.left_forearm` is element A.
- Frame 2: `viking.left_forearm` is element Q because the drawing was revised.
- The system matches them by semantic part identity, not array index.

Matching should consider explicit IDs first, then semantic part IDs, then carefully constrained geometric/style similarity. Ambiguous matches must be surfaced for review, not guessed silently.

Handle:
- Added parts.
- Removed parts.
- Occluded parts.
- Different point counts.
- Different topology.
- Different silhouettes.
- Held drawings and exposure.
- Parts that change shape rather than merely translate.

Do not interpolate incompatible path topology by blindly pairing point indexes. Use path resampling/alignment where appropriate, or ask the AI to draw a true breakdown/in-between.

## C2. Add animation clips and reusable actions

Support reusable clips such as:
- Idle.
- Walk.
- Run.
- Jump.
- Land.
- Turn.
- Attack.
- Block.
- Hit reaction.
- Fall.
- Recover.

Each clip should include:
- Name and duration.
- Start/end frame and loop settings.
- Key poses and breakdowns.
- Timing/exposure.
- Easing.
- Root motion settings.
- Optional events/markers.
- Character/skeleton binding.
- Preview and blending rules where supported.

**Example:** “Create a 24-frame looping walk cycle at 12 FPS.” The agent creates contact, down, passing and up poses for each leg, with opposing arm swing, then checks loop continuity.

## C3. Motion arcs, spacing and foot contacts

Implement animation-analysis data and visual overlays:
- Motion path for selected parts and end effectors.
- Arc handles/editing.
- Position samples over time.
- Spacing visualization.
- Contact, passing and release markers.
- Planted-foot constraints.
- Root-motion path.
- Loop seam inspection.

**Example:** During a walk cycle, the left foot stays fixed during its contact interval while the body advances. The foot should not slide across the ground. The opposite arm swings naturally.

Add a motion inspector that flags:
- Foot sliding.
- Sudden position jumps.
- Unintended scale changes.
- Discontinuous rotation.
- Broken loop seams.
- Unreachable IK targets.
- Excessive spacing changes.

## C4. Improve interpolation quality

Support:
- Position, rotation and scale interpolation.
- Angle wrap handling.
- Per-channel easing.
- Hold/stepped animation.
- Bézier/custom easing where appropriate.
- Arc-aware position interpolation.
- Quaternion is not required for 2D rotation; use a documented shortest-angle strategy.
- Stable interpolation when frames are inserted or deleted.

Test edge cases: 359° to 1°, zero-length paths, missing keys, repeated keys, held drawings and negative/overshoot easing.

## C5. Character consistency and model sheets

Add a structured character asset/model sheet:
- Front, side, back and three-quarter views.
- Head/body proportions.
- Color palette.
- Costume and prop definitions.
- Distinctive visual features.
- Semantic part naming.
- Approved reference poses.
- Character revision/version.

The AI should consult the same model sheet when drawing new frames or scenes.

**Example:** If the Viking's helmet has two short curved horns and a blue cheek guard, those features must remain consistent in a side view, a running pose and an attack pose. The AI should inspect references before creating a new pose.

---

# Phase D — Turn the AI into an actual animator

## D1. Use an animation-aware planning pipeline

For a request such as:

> “Animate this Viking running toward the camera, stopping, raising his axe and striking an enemy.”

The AI should not immediately draw arbitrary frames. It should plan:

1. Inspect the project, character model sheet, canvas, layers, existing rig and frame rate.
2. Identify missing assets or unclear instructions.
3. Build a shot/action plan.
4. Define key poses and timing.
5. Decide whether to use existing rigged parts, new drawings or a hybrid approach.
6. Create key poses.
7. Inspect silhouette, anatomy, proportions and staging.
8. Create breakdowns and in-betweens.
9. Add secondary motion (cloth, beard, weapon follow-through).
10. Preview at actual playback speed.
11. Inspect loop/transition/contact issues.
12. Correct problems and summarize the final result.

The plan must be persistent and resumable. A model response ending or provider retry must not cause the agent to forget what it has already completed.

## D2. Teach animation principles explicitly

The system prompt, task planner and quality inspector should understand:
- Staging and silhouette clarity.
- Anticipation.
- Squash and stretch.
- Timing and spacing.
- Follow-through and overlapping action.
- Arcs.
- Secondary action.
- Slow in/slow out.
- Weight and balance.
- Contact and impact.
- Pose-to-pose and straight-ahead workflows.

These principles must translate into observable checks and drawing decisions, not merely appear as inspirational prompt text.

**Example — axe attack:**
- Anticipation: shoulders and torso wind back; axe moves behind the body.
- Acceleration: hips and torso rotate into the strike.
- Impact: clear contact pose with readable silhouette.
- Follow-through: axe and hands continue slightly after torso deceleration.
- Recovery: body regains balance and weapon settles.

The AI should create and inspect these poses, not just state that it understands them.

## D3. Vision-based quality control

Use the existing inspector as the foundation. Add structured inspection modes for:
- Full composition.
- Character silhouette.
- Anatomy/proportion.
- Individual body part.
- Layer overlap/occlusion.
- Key-pose comparison.
- Motion path and spacing.
- Playback/contact sheet.
- Loop seam.

The agent should compare its output with the task goal and reference/model sheet.

A critique should be actionable, e.g.:
- “The right forearm intersects the torso unexpectedly.”
- “The left foot moves during its planted interval.”
- “The helmet horns changed shape between key poses.”
- “The axe silhouette is hidden behind the head at impact.”

The correction should target only the relevant part/frame whenever possible.

## D4. Quality gates and completion criteria

Do not mark a stage complete because tools returned success. Require verification.

For each stage:
- State expected result.
- Execute operations.
- Inspect resulting document/preview.
- Check structural constraints.
- Correct failures.
- Mark verified only after checks pass.

The final task report should list:
- Frames and layers created/modified.
- Rig/clip assets created.
- Inspections performed.
- Known limitations or unresolved issues.
- Whether playback and save/reopen were tested.

---

# Phase E — Provider-independent native agent and agent integration

## E1. Route providers through one native tool contract

Audit `AiArtistProviders.kt`, `AiAnimationAgent.kt` and all entry points, including the autonomous artist action.

All providers advertised as supporting native drawing should use the same typed tool definitions, validation, execution, inspection and working-memory contract.

Requirements:
- Provider adapter only translates request/response formats.
- Core document operations are provider-independent.
- Tool schemas and versions are consistent.
- Unsupported features are reported before execution.
- No silent fallback from native drawing to plain chat or image generation.
- Preserve provider-specific limits and retry handling.
- Add tests for every supported provider adapter.

If a provider cannot support tool calling or vision, explain the limitation and offer an explicit reduced mode.

## E2. Add an external agent/MCP interface

Consider exposing WeAnimate's native operations through a documented local agent interface so external coding/creative agents can operate the studio.

Potential tools:
- `studio.inspect`
- `studio.read_document`
- `studio.draw_stroke`
- `studio.edit_path`
- `studio.create_layer`
- `studio.create_frame`
- `studio.create_keyframe`
- `studio.create_rig`
- `studio.solve_ik`
- `studio.preview_animation`
- `studio.undo_transaction`

Security requirements:
- Explicit user authorization.
- Project-scoped access.
- No arbitrary filesystem access.
- Validate every operation.
- Confirmation for destructive actions.
- Clear connection status and revoke controls.

Do not make MCP integration a blocker for core in-app AI functionality.

---

# Phase F — Performance, reliability and production readiness

## F1. Rendering and memory

Measure before optimizing. Profile:
- Large canvases.
- Thousands of strokes.
- Many layers.
- Long timelines.
- Onion skin with multiple neighboring frames.
- Rig deformation.
- Live AI drawing.
- High-resolution export.

Use caching, invalidation and background work carefully. Avoid rerendering the entire document for every point update if the renderer can safely update a smaller region.

## F2. Persistence and recovery

Test:
- Save during/after AI drawing.
- App pause and process recreation.
- Interrupted agent task.
- Provider timeout/retry.
- Undo after reopening.
- Old project migration.
- Missing/invalid rig references.
- Large project load and save.

Persist enough task state to resume safely, but never replay a non-idempotent drawing operation merely because a network response was lost.

## F3. Accessibility and interaction

All new rigging and animation controls must work with:
- Touch.
- Stylus.
- Mouse/trackpad where supported.
- Different screen sizes and orientations.

Provide clear selected-bone, selected-path, active-frame and active-layer states. Avoid relying on color alone to communicate status.

---

# 2. Required implementation milestones

Complete in this order unless repository evidence demonstrates a dependency that requires a change. Explain any reorder in the task notes.

| Milestone | Deliverable | Exit condition |
|---|---|---|
| M0 | Architecture audit and baseline tests | Current behavior documented; build/test baseline recorded |
| M1 | Drawing transactions and progressive stroke execution | Live drawing, pause/cancel, undo and save/reopen pass |
| M2 | Path/control-point editing and canvas notes | Existing artwork can be refined without destructive redraw |
| M3 | Semantic IDs and robust frame correspondence | Reordered/added/removed elements do not cause incorrect tween matches |
| M4 | Skeleton hierarchy and rig UI | Bones persist, load and pose correctly |
| M5 | Weight binding and IK | Arms/legs bend naturally; unreachable targets are handled |
| M6 | Motion paths, contacts and clips | Walk-cycle foot contacts and loop checks pass |
| M7 | AI animation planner and QC | Agent can plan, create, inspect and repair a multi-pose action |
| M8 | Provider parity and optional MCP | Advertised providers use the same verified native contract |
| M9 | Performance and regression hardening | Large project, lifecycle and device tests pass |

At the beginning of each milestone:
1. Read this specification and the relevant implementation.
2. Identify exact files and data flows.
3. Write a short implementation plan.
4. Implement the smallest complete vertical slice.
5. Add/update tests.
6. Build and run tests.
7. Update this document's progress section with actual results.
8. Do not claim completion if only the UI or data model exists.

---

# 3. Mandatory test scenarios

Build automated tests and, where possible, repeatable UI/end-to-end scenarios for these cases.

## Scenario 1 — Native illustration, not a flattened image

Prompt: “Draw a full-body Viking with a round shield and double-headed axe.”

Pass criteria:
- Artwork is composed of editable native elements.
- Separate logical layers exist.
- AI can identify the head, torso, arms, legs, shield and axe.
- User can select and edit individual parts.
- No flattened generated image is used as a substitute for the drawing.

## Scenario 2 — Local correction

Prompt: “Make only the left horn of the helmet shorter. Preserve the other horn and helmet outline.”

Pass criteria:
- AI inspects and targets the correct element/points.
- Unrelated artwork remains unchanged.
- Undo restores the exact previous state.

## Scenario 3 — Live drawing and cancellation

Prompt: “Sketch a running character.”

Pass criteria:
- Strokes appear progressively.
- User can pause and resume.
- Cancellation leaves a valid project.
- One AI transaction can be undone without undoing earlier user work.

## Scenario 4 — Semantic in-between

Create two poses where the same semantic arm part has a different element ID, different point count and changed list position.

Pass criteria:
- Correspondence uses semantic identity.
- No unrelated limb is matched because it happens to occupy the same array index.
- Incompatible topology is handled safely.
- Ambiguous correspondence is reported.

## Scenario 5 — Rigged arm

Create upper arm and forearm bones with an elbow joint.

Pass criteria:
- Hand target moves the two-bone chain.
- Elbow bends in the intended direction.
- Joint limits are respected.
- Shield/weapon attached to hand follows correctly.
- Save/reopen preserves the rig and pose.

## Scenario 6 — Walk cycle

Prompt: “Create a 24-frame looping walk cycle at 12 FPS.”

Pass criteria:
- Contact, down, passing and up poses are identifiable.
- Arms counter-swing against legs.
- Planted feet do not slide beyond an agreed tolerance.
- Loop seam is continuous.
- Playback matches the requested frame rate.

## Scenario 7 — Multi-stage attack

Prompt: “The Viking raises his axe, strikes downward, follows through and returns to a guarded stance.”

Pass criteria:
- Anticipation, action, impact, follow-through and recovery are visible.
- Character proportions and costume remain consistent.
- The axe remains attached to the hand.
- AI inspects playback and corrects identified defects.

## Scenario 8 — Provider parity

Run the same native drawing task through each provider advertised as supporting the native artist.

Pass criteria:
- Same native tool contract and document semantics.
- Same safety and confirmation rules.
- Clear error reporting for unsupported vision/tool capabilities.
- No silent plain-chat downgrade.

## Scenario 9 — Persistence and lifecycle

Interrupt a task, background the app, reopen the project and resume.

Pass criteria:
- No duplicated strokes or keyframes.
- No corrupted document.
- Completed operations remain completed.
- Pending operations are safely resumable or clearly marked failed.

---

# 4. Definition of done

A feature is complete only when all applicable conditions are true:

- [ ] Data model and serialization are implemented.
- [ ] Existing project compatibility is preserved.
- [ ] UI is usable on Android touch/stylus devices.
- [ ] AI tool schema and system instructions are updated.
- [ ] Tool execution validates input and reports structured results.
- [ ] Vision/inspection can verify the result.
- [ ] Undo/redo and cancellation work.
- [ ] Unit and integration tests pass.
- [ ] Build succeeds.
- [ ] No known regression in drawing, playback, save/load or export.
- [ ] Documentation and this roadmap are updated with actual implementation status.

Do not mark a milestone complete merely because source code compiles.

---

# 5. Progress tracker

The following statuses are intentionally conservative. The prior inspection identified existing foundations, but the new capabilities below have not been verified as completed.

- [ ] M0 — Architecture audit and baseline tests
- [ ] M1 — Drawing transactions and progressive stroke execution
- [ ] M2 — Path/control-point editing and canvas notes
- [ ] M3 — Semantic IDs and robust frame correspondence
- [ ] M4 — Skeleton hierarchy and rig UI
- [ ] M5 — Weight binding and inverse kinematics
- [ ] M6 — Motion paths, contacts and reusable clips
- [ ] M7 — AI animation planner and visual quality control
- [ ] M8 — Provider parity and optional MCP integration
- [ ] M9 — Performance, persistence and regression hardening

**Agent update rule:** After completing a milestone, update this checklist and add a dated implementation note below describing files changed, tests run, build result, known limitations and the next milestone. Never check an item based only on intention or partial implementation.

## Implementation notes

_Add dated entries here as work is completed. Do not delete earlier entries; append new ones._

---

# 6. Final product vision

WeAnimate should let a user say:

> “Create a consistent Viking character, rig him, animate a convincing walk cycle, then make him stop, raise his axe and perform a powerful downward strike.”

The AI should be able to:
- Understand the character and the animation request.
- Inspect existing artwork and references.
- Draw editable artwork directly in the studio.
- Organize parts and layers.
- Create and bind a skeleton.
- Pose the character with IK.
- Generate key poses and breakdowns.
- Create believable in-betweens.
- Respect timing, arcs, weight and foot contacts.
- Preview the animation.
- Identify defects and repair them.
- Save a clean, editable project the human animator can continue editing.

**Success is not an impressive AI preview. Success is a reliable, editable animation project with coherent drawing, believable motion, safe operations and a workflow that a human animator can trust.**
