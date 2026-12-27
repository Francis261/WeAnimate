# WeAnimate — Device Smoke-Test Checklist

Run this checklist on a real Android phone (and a tablet/foldable if available) before submitting a release bundle to Google Play.

## 1. Install, Launch & Navigation
- [ ] Cold launch opens Home cleanly with no crash or ANR.
- [ ] Starter projects appear and open into the Editor.
- [ ] Create a new project (1:1, 16:9, 9:16), rename, duplicate, move to folder, and delete.
- [ ] System Back button exits fullscreen preview first, then saves and returns to Home.
- [ ] Rotate device / resize split-screen: wide studio hub and sidebars adapt cleanly with no clipped buttons.

## 2. Core Drawing & Canvas Tools
- [ ] Draw with multiple brush categories (Pen, Pencil, Watercolor, Blur brush) and verify live preview + Undo/Redo.
- [ ] Custom Brush Tuning: adjust spacing/jitter/taper/pressure/flow, save a variant, reload project, verify variant persists.
- [ ] Ruler guide: toggle from Draw sub-tools and quick tool rail; confirm strokes snap accurately along the ruler.
- [ ] Paint Bucket: flood-fill closed region and whole-layer mode; verify undo restores cleanly.
- [ ] Eyedropper picks exact rendered canvas color.
- [ ] Shapes & Text Studio: add styled text with effect + kinetic animation; double-tap to edit, drag to reposition.
- [ ] Selection: verify **Stroke** tap selects individual elements while **Lasso** freehand loop selects enclosed elements with Duplicate, Copy To, Move To, Save as Asset, and Delete.
- [ ] Grouping & Locking: insert an asset (auto-grouped), drag it as one unit without scattering, resize/rotate with handles, lock/unlock, group/ungroup.
- [ ] Virtual Drawing Controller: enable pointer, switch cursor icon shapes, adjust size/thickness/opacity/Y-offset/loupe, verify Precision loupe stays above cursor across densities.

## 3. Media, Audio & Voiceover
- [ ] Photo Picker imports an image without requesting broad storage permissions; test background removal (ML Kit / flood-fill).
- [ ] Import background music and frame SFX clips; verify playback sync and audio scrubbing.
- [ ] Tap Record Voiceover:
  - [ ] Deny mic permission -> verify graceful status message (no crash).
  - [ ] Grant mic permission -> record, stop, play back on timeline, mute/unmute.

## 4. Assets, Backups & Export
- [ ] Select multiple timeline frames -> tap Save as Asset (both with BG and transparent/no BG) -> insert into canvas.
- [ ] Export `.weasset.json` from My Assets -> share sheet opens without freezing -> re-import into My Assets.
- [ ] Export `.weanim` project backup -> share sheet opens (verify no FileProvider crash) -> import back and confirm drawings, BGM, voiceover, SFX, and reference image are restored.
- [ ] Export **MP4**, **GIF**, **Timelapse**, and **Sprite Sheet** -> preview playback -> Save to Gallery -> verify file appears in Movies/WeAnimate or Pictures/WeAnimate -> Share sheet works.

## 5. Cloud Backup & AI Features
- [ ] Sign in with Google via Credential Manager bottom sheet.
- [ ] Back up projects, sync My Assets (including a multi-frame animated asset with transparent BG + pin), and sync brush favorites/variants.
- [ ] Reinstall / sign in on a second device (or clear app data) -> download cloud projects, animated assets (all frames + FPS + transparency), and brushes.
- [ ] Test AI Studio Chat / AI Asset Generator (confirm clean error handling when offline).
- [ ] Sign out cleanly and verify no permission-denied errors or crashes occur.
