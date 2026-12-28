# WeAnimate — Remaining AI Animation Studio Work

> **Purpose:** This is the active implementation backlog for the coding agent. The foundational work described in the earlier roadmap has already been added. Do not rebuild those systems or mark this document complete because a class, UI panel, or unit test exists. Close the remaining gaps below by tracing the production call path, implementing the missing behavior, and proving it works in the app.

## Mission and engineering rules

WeAnimate must become a reliable 2D animation studio in which an AI can create and edit native artwork, rig characters, animate them, inspect playback, and repair defects. The final project must remain editable by a human animator.

1. Inspect current source, callers, models, persistence, renderer and tests before modifying anything. Existing file names and this backlog are clues, not a substitute for code inspection.
2. Extend the existing implementation. Do not create duplicate engines, parallel data models or fake/demo-only controls.
3. Preserve existing projects and old JSON. Use backward-compatible defaults and migrations.
4. Keep all AI edits reversible. Preserve user work, undo/redo, cancellation and recovery.
5. Every UI control and advertised AI tool must call a real production implementation and report errors honestly.
6. Do not mark work done because a method compiles or a unit test checks only a helper. Verify the full path from UI/AI request to document mutation, renderer, playback and save/reopen.
7. Keep the app responsive on Android phones and tablets. Move expensive work off the UI thread and measure before optimizing.
8. After each vertical slice, run focused tests, the full unit test suite and an Android build. Record exact commands and results.
9. Never delete earlier implementation notes. Append dated notes with files changed, tests, build results, device checks and remaining limitations.

## Existing foundations — do not rebuild

The previous code review and implementation log report that the project now has:
- Versioned native drawing-operation contracts, validation, operation deduplication and progressive drawing foundations.
- Native path editing operations, canvas annotations and undo/redo support.
- Semantic element/part correspondence and semantic tweening foundations.
- Hierarchical skeleton models, FK transforms, skin weights, weight painting, rigid attachments and a two-bone IK solver.
- Skeleton deformation and rig overlays in the renderer, plus rig/path/notes/clip/inspection UI.
- Motion analysis, motion-arc overlays, clip metadata and inspection modes.
- Animation QC evaluation and a stage-advancement gate.
- OpenAI-compatible and Anthropic native-artist provider adapter foundations.
- A project-scoped StudioToolBridge dispatcher.
- SVG/Godot/atlas export and automated tests.

These are foundations to complete and validate. Do not claim that all professional animation behavior is solved merely because these components exist.

---

# Priority 0 — Correctness blockers

## P0.1 Implement real pole-vector IK

**Known gap:** The IK target model stores pole-vector coordinates (poleX / poleY), but the reviewed solver chooses bend direction from a boolean (bendClockwise) rather than using the pole vector.

**Implement:**
- Use the pole vector to determine the preferred bend direction for the two-bone chain.
- Keep the clockwise option only as a fallback when no valid pole vector is supplied.
- Respect upper/lower joint limits and preserve chain lengths.
- Handle targets inside minimum reach, outside maximum reach, near-zero chain lengths, straight and fully folded poses.
- Keep the torso/root fixed unless the user explicitly enables root movement.
- Return a structured result indicating reachability, actual end-effector position, applied joint angles and any clamping.

**Example:** Drag a Viking's right hand to the axe handle. Move the pole handle around the elbow: the elbow must follow the pole direction smoothly without flipping unexpectedly. The shoulder and torso must remain stable.

**Acceptance tests:**
- Changing only the pole vector changes the elbow bend to the expected side.
- Same inputs always produce the same pose.
- Joint limits and segment lengths remain within tolerance.
- Unreachable targets are clamped and visibly reported.
- Save/reopen preserves the IK target and result.

## P0.2 Animate skeleton poses over time

**Known gap:** The reviewed code can save bone-pose keyframes, but a complete bone-pose interpolation path driving playback was not found.

**Implement:**
- Store pose keys against a stable skeleton ID, bone IDs and frame/time.
- Interpolate local bone transforms between adjacent keys, including shortest-angle rotation interpolation and per-channel easing.
- Support held/stepped poses, missing channels and inserted/deleted keyframes.
- Evaluate the pose at the active playback frame and feed it into FK, skin deformation and rigid attachments before rendering.
- Ensure scrubbing, playback, onion-skin/inspection modes, export and save/reopen use consistent evaluated poses.
- Add undo/redo for pose-key editing.

**Example:** Create a contact pose at frame 1 and passing pose at frame 7. Scrubbing frames 2–6 must show the arm and leg bones moving continuously; bound artwork and a hand-held shield must follow the evaluated pose.

**Acceptance tests:**
- Two or more bone-pose keys produce different, interpolated poses at intermediate frames.
- 359° to 1° takes the short rotation path.
- Held keys do not drift.
- Deformation updates during playback and scrubbing.
- Serialized projects reopen with identical poses.

## P0.3 Turn the walk-cycle scaffold into an actual walk cycle

**Known gap:** The reviewed walk-cycle generator creates a clip/timing scaffold and markers; that alone does not create the actual four key poses or animate a skeleton.

**Implement:**
- Generate or guide creation of contact, down, passing and up poses for both legs.
- Counter-swing arms, animate hips/torso vertical movement and maintain coherent root motion.
- Use the real skeleton pose-keyframe system from P0.2 when a rig exists.
- For unrigged artwork, create explicit editable breakdown drawings or clearly ask the user/agent to supply them. Do not pretend markers are animation.
- Support requested frame count and FPS; default example: 24 frames at 12 FPS.
- Make loop start/end poses and root motion consistent.

**Example:** “Create a 24-frame looping walk cycle at 12 FPS.” The timeline must contain real pose keys or editable drawings, and pressing Play must visibly animate the character.

**Acceptance tests:**
- Contact/down/passing/up poses exist for both legs.
- Arms counter-swing.
- The character visibly animates during playback.
- The clip loops without a visible pop.
- Exported playback matches the editor preview and requested FPS.

## P0.4 Connect foot-contact analysis to real QC

**Known gap:** A planted-foot slide detector exists, but the reviewed project-QC path did not pass a planted-foot contact interval into it. A detector that is never supplied the required contact data cannot validate foot sliding.

**Implement:**
- Represent foot-contact intervals/targets explicitly in clip or pose metadata.
- Pass those intervals and evaluated foot positions into the project QC evaluator.
- Measure slide distance only while a foot is marked planted.
- Report which foot, frame range, measured drift and configured tolerance.
- Distinguish missing contact metadata from a passing result; do not silently report success when the test cannot run.
- Offer an actionable correction path: adjust root motion, foot target or pose keys.

**Acceptance tests:**
- A stationary planted foot passes.
- A sliding planted foot produces a blocker with exact frame range.
- A swinging foot is not incorrectly flagged as planted.
- Missing contact data is reported as not evaluated or a configured warning, never as a clean pass.

## P0.5 Make QC gates impossible to bypass

**Known gap:** The reviewed stage-advancement logic had a maximum-attempt condition that could permit advancement even when blockers remained.

**Implement:**
- Block advancement whenever unresolved BLOCKER findings exist, regardless of attempt count.
- Reaching a retry limit must transition to a clear terminal/manual-review state, not silently approve the stage.
- Separate retry limit reached from quality passed.
- Require a fresh QC run against the current document revision before stage completion.
- Prevent stale QC results from approving newer edits.
- Show blocker details and affected frames/elements to the agent and user.
- Permit an explicit user override only if intentionally supported; record the override and never label it as a QC pass.

**Acceptance tests:**
- Blockers remain blockers after the retry limit.
- A document edit invalidates the previous QC result.
- Only a fresh passing evaluation advances the stage.
- The agent cannot mark its own task complete while blockers remain.

---

# Priority 1 — Complete the agent workflow

## P1.1 Connect StudioToolBridge to a real production agent

**Known gap:** StudioToolBridge has a dispatcher and tests, but the review did not find a production caller of StudioToolBridge.dispatch. A tested dispatcher is not an integrated external-agent connection.

**Implement:**
- Trace the intended local/external agent entry point and connect it to the bridge.
- Define a real session lifecycle: create, authenticate, authorize project, dispatch, cancel, expire and revoke.
- Scope every session to one project and the minimum allowed operations.
- Reuse the native tool executor, validation, transaction/undo and confirmation rules; do not implement a second document mutation path.
- Validate command payload size, schema version, coordinates, IDs and allowed operation names.
- Return structured results and affected IDs to the calling agent.
- Reject path traversal, unauthorized project access, expired tokens and destructive operations without approval.
- Do not expose a local unauthenticated network listener. Document transport, binding address, authentication and threat model.
- Add a real integration test that invokes the bridge through the production entry point, not just direct dispatcher unit tests.

**Acceptance example:** An authorized agent connects to a selected WeAnimate project, inspects the canvas, draws one native stroke, reads the operation result, edits that stroke, and receives a clear denial when it attempts to access another project.

## P1.2 Make the AI animation planner genuinely multi-stage and resumable

**Verify and complete:**
- Persist the plan, current stage, completed operations, pending operations, identified issues and QC results.
- Resume after process death/provider retry without duplicating completed work.
- Require inspect → plan → key poses → breakdowns/in-betweens → preview → QC → correction.
- Make the agent inspect the actual current canvas and playback, not rely only on its own textual description.
- Include character references/model sheets, active canvas notes, skeleton state, FPS and timeline context in planning.
- Add explicit checkpoints and user approval for destructive edits.
- Ensure the AI can stop and ask for clarification when required references or parts are missing.

**Example:** For “run, stop, raise the axe, strike and recover”, create a shot/action plan, pose timing, actual poses, breakdowns, preview, QC report and corrections. The agent must not declare completion based only on successful tool calls.

## P1.3 Improve visual animation quality inspection

**Known gap:** Silhouette, motion-path, contact-sheet and loop-seam image modes are useful inspection views, but they do not by themselves prove correct anatomy, balance, weight, staging or convincing action.

**Implement a practical inspection rubric:**
- Silhouette readability and limb separation.
- Character proportion consistency against the model sheet.
- Joint direction, limb length and body balance.
- Foot/hand/prop contact and attachment.
- Motion arcs, spacing, acceleration and deceleration.
- Anticipation, impact, follow-through and recovery.
- Loop/transition continuity and frame pops.
- Clipping, off-canvas content and unintended overlaps.

Use measurable checks where possible and vision-model review where visual judgment is needed. Each finding must include evidence (frame/region), severity, confidence and a suggested repair. Do not claim objective anatomy detection if it is only a model-generated opinion.

**Acceptance example:** An axe attack must show anticipation, a readable strike, impact/follow-through and recovery; the axe stays attached to the hand, and the AI identifies and repairs an intentionally broken contact or abrupt frame pop.

## P1.4 Validate provider parity in real requests

**Known gap:** OpenAI-compatible and Anthropic adapter foundations exist, but provider readiness tests do not prove complete real request/response/tool execution parity. Ollama support must not be claimed unless an adapter actually supports it.

**Implement and test:**
- Exercise the same native drawing and animation task through every provider advertised as supporting native artist tools.
- Verify image/vision payload behavior, JSON parsing, malformed responses, tool retries, cancellation and error reporting.
- Ensure all providers use the same native operation validation, permission and undo path.
- Show accurate capability flags per provider/model (vision, context, structured output, direct image generation if applicable).
- Never silently fall back to plain chat or image generation.
- Clearly explain unsupported capabilities and provide an intentional fallback.

**Acceptance tests:** Mocked contract tests plus at least one real end-to-end request for each supported protocol/configuration. Keep credentials out of logs and test artifacts.

---

# Priority 2 — Robustness, usability and release quality

## P2.1 Verify stable path-point editing

The path editor and touch handles exist. Audit whether points have stable identities or whether edits rely on array indexes that become invalid after insertion/deletion.

If stable addressing is missing, implement stable point IDs or a safe revision-aware addressing strategy. Stale point references must be rejected instead of editing the wrong point.

**Acceptance tests:** Insert/delete/reorder points, then apply a later AI edit to a previously identified point. It must affect the intended point, preserve style/pressure and support undo/redo and save/reopen.

## P2.2 Performance profiling on real Android hardware

Automated 1,296-stroke tests are not a substitute for device profiling.

Measure on a real supported Android phone/tablet:
- Canvas frame time during pan/zoom and playback.
- Drawing latency while AI operations stream in.
- Memory use for large projects and multiple inspection bitmaps.
- Rig deformation cost for many bound points/bones.
- Timeline scrubbing and onion-skin cost.
- Export time and memory.
- Behavior when the app is backgrounded during a long task.

Record device model, Android version, project size, measurements and regressions. Establish budgets before optimizing.

## P2.3 Process-death and recovery testing

Test force-stop/process death, background/foreground, low-memory recreation, network loss, provider timeout and cancellation during a multi-operation task.

Requirements:
- Persist transaction/task checkpoints safely.
- Resume without duplicate strokes, notes, frames or keyframes.
- Never leave a half-written/corrupted project.
- Clearly distinguish completed, pending, failed and needs-user-review operations.
- Preserve user changes made while an AI task was paused.

## P2.4 End-to-end UI and playback validation

Use the actual Android app, not only JVM/Robolectric helpers:
- Create/import artwork.
- Open Animation Lab.
- Create a rig and bind artwork.
- Drag an IK target and pole handle.
- Create bone pose keys and play/scrub.
- Generate a walk cycle and play it.
- Run QC with both passing and failing examples.
- Use AI native tools through each supported provider.
- Save, close and reopen the project.
- Export and inspect the result.

Fix touch target size, scrolling, keyboard, accessibility, orientation and phone-sized layout issues discovered during testing.

---

# Required end-to-end acceptance scenarios

Do not close this backlog until these scenarios pass in the actual app, with evidence.

## Scenario A — Viking character and rig
Create a Viking from native editable strokes on named layers. Create a humanoid rig, bind arms/legs, attach an axe to the hand and shield to the other hand. Drag hand and pole-vector targets. Verify deformation, chain lengths, joint limits and prop attachment.

## Scenario B — Pose animation
Create at least two skeleton pose keys. Scrub and play intermediate frames. Verify bones, skin deformation and rigid attachments update continuously and save/reopen correctly.

## Scenario C — Walk cycle
Request a 24-frame, 12-FPS loop. Verify actual contact/down/passing/up poses, opposing arm swing, root motion, planted-foot stability and a clean loop seam. A timeline containing only markers is a failure.

## Scenario D — Attack animation
Create anticipation, axe raise, strike, impact, follow-through and recovery. Preview at actual FPS. Verify the axe remains attached, contact is readable and QC catches deliberate defects.

## Scenario E — QC blocker enforcement
Inject a known blocker, exhaust the retry count and attempt stage advancement. The stage must remain blocked/manual-review; no maximum-attempt bypass is allowed. Edit the document and verify stale QC cannot pass it.

## Scenario F — External agent bridge
Use the actual production connection to inspect and edit one project. Verify session authorization, project isolation, cancellation, structured results and denial of unauthorized/destructive actions.

## Scenario G — Provider parity
Run the same native operation workflow through every advertised supported provider. Compare operation semantics, errors, vision support, cancellation and undo.

## Scenario H — Recovery
Interrupt a multi-step AI task, kill/restart the app and resume. Verify no duplicate operations, corruption or loss of completed work.

---

# Definition of done

A task is complete only when all applicable items are true:

- [ ] Real production call path exists from UI/AI request to implementation.
- [ ] Data model and backward-compatible serialization are correct.
- [ ] Rendering/playback reflects the data correctly.
- [ ] Android UI is usable on a phone and supports touch/stylus.
- [ ] AI tool schemas and system prompts accurately describe the capability.
- [ ] Validation, errors, permissions, cancellation and undo/redo work.
- [ ] Focused unit and integration tests pass.
- [ ] End-to-end app scenario passes.
- [ ] Save/reopen and export are verified.
- [ ] Full unit test suite and Android build pass.
- [ ] Any device-only requirement has actual device evidence.
- [ ] Known limitations are documented honestly.

## Active checklist

### Priority 0 — correctness
- [ ] P0.1 Pole-vector-aware two-bone IK.
- [ ] P0.2 Bone-pose keyframe interpolation wired into playback/rendering.
- [ ] P0.3 Real walk-cycle poses and visible playback, not only a clip scaffold.
- [ ] P0.4 Foot-contact metadata wired into project QC.
- [ ] P0.5 QC blockers cannot be bypassed by retry limits or stale results.

### Priority 1 — AI workflow
- [ ] P1.1 Connect StudioToolBridge to an authenticated production agent entry point.
- [ ] P1.2 Complete persistent, resumable multi-stage animation planning and correction.
- [ ] P1.3 Add evidence-based animation quality inspection and repair.
- [ ] P1.4 Prove real provider parity for every advertised provider/model.

### Priority 2 — release readiness
- [ ] P2.1 Verify/fix stable path-point identity and stale-reference safety.
- [ ] P2.2 Profile large projects on real Android hardware.
- [ ] P2.3 Verify process-death, background and interrupted-task recovery.
- [ ] P2.4 Complete actual-device UI, playback, persistence and export tests.

## Agent execution order

1. Start with P0.1–P0.5. These are correctness blockers for claiming professional rigging and animation.
2. Build pose-key interpolation before implementing a real walk cycle; the walk cycle depends on it.
3. Wire foot contacts and QC blockers before trusting automated animation completion.
4. Connect the external agent bridge only after the native operation path and permissions are stable.
5. Complete planner, visual inspection and provider parity.
6. Finish device profiling, recovery and full end-to-end validation.
7. Update the active checklist only after acceptance tests pass. Add a dated implementation note for each completed priority, listing changed files, exact test/build commands and results, device evidence and remaining limitations.
8. Do not commit or push unless the user asks.

## Final product standard

A user can ask WeAnimate to create a consistent character, rig it, animate a convincing walk, perform an action, inspect the result and repair defects. The result is a native editable project with real pose-driven playback, trustworthy quality checks, safe undo/recovery and a workflow a human animator can continue editing.

**A green unit-test report is not the product. The product is correct, convincing animation working in the actual Android app.**
