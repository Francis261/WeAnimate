const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any user cloud backup paths", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauth.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/projects/proj_1`).set({
      userId: ALICE_UID,
      title: "Hack",
      fps: 12,
      frameCount: 12,
      aspectRatio: 1.0,
      layerCount: 1,
      payload: { title: "Hack" },
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(unauth.collection(`users/${ALICE_UID}/assets`).get());
  await assertFails(unauth.doc(`users/${ALICE_UID}/preferences/studio`).get());
});

test("Owner can create, update, list, and delete cloud projects matching Kotlin payloads", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).set({
      userId: ALICE_UID,
      title: "Bouncing Ball",
      fps: 12,
      frameCount: 24,
      aspectRatio: 1.0,
      layerCount: 2,
      payload: { id: "proj_1", title: "Bouncing Ball", layers: [] },
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(alice.collection(`users/${ALICE_UID}/projects`).get());

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      title: "Bouncing Ball v2",
      fps: 24,
      frameCount: 36,
      aspectRatio: 1.0,
      layerCount: 3,
      payload: { id: "proj_1", title: "Bouncing Ball v2", layers: [] },
      updatedAt: updated,
    })
  );

  // Reject ghost field and future timestamp
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_2`).set({
      userId: ALICE_UID,
      title: "Shadow",
      fps: 12,
      frameCount: 12,
      aspectRatio: 1.0,
      layerCount: 1,
      payload: {},
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  // Reject immutable createdAt mutation
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  await assertSucceeds(alice.doc(`users/${ALICE_UID}/projects/proj_1`).delete());
});

test("Cross-user access is denied for projects, assets, and preferences", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${BOB_UID}/projects/p1`).set({
      userId: BOB_UID,
      title: "Bob Private",
      fps: 12,
      frameCount: 12,
      aspectRatio: 1.0,
      layerCount: 1,
      payload: {},
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`users/${BOB_UID}/assets/a1`).set({
      userId: BOB_UID,
      name: "Bob Prop",
      folder: "Props",
      tags: "hat",
      elementCount: 0,
      elements: [],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.doc(`users/${BOB_UID}/preferences/studio`).set({
      userId: BOB_UID,
      favoriteBrushes: ["PEN"],
      recentBrushes: ["PEN"],
      brushPresets: [],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(alice.doc(`users/${BOB_UID}/projects/p1`).get());
  await assertFails(alice.collection(`users/${BOB_UID}/projects`).get());
  await assertFails(alice.doc(`users/${BOB_UID}/assets/a1`).delete());
  await assertFails(alice.doc(`users/${BOB_UID}/preferences/studio`).get());
});

test("Owner can sync assets and studio preferences", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/assets/asset_1`).set({
      userId: ALICE_UID,
      name: "Star Badge",
      folder: "FX",
      tags: "sparkle gold",
      elementCount: 1,
      elements: [{ c: 123, w: 0.02 }],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/preferences/studio`).set({
      userId: ALICE_UID,
      favoriteBrushes: ["PEN", "DIP_PEN_HARD"],
      recentBrushes: ["PEN"],
      brushPresets: [{ id: "bp1", name: "Crisp Ink", baseStyle: "DIP_PEN_HARD" }],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject userId spoofing
  await assertFails(
    alice.doc(`users/${ALICE_UID}/assets/asset_bad`).set({
      userId: BOB_UID,
      name: "Spoof",
      folder: "",
      tags: "",
      elementCount: 0,
      elements: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Owner can create and update multi-frame animated assets with transparency and pin flags", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 4000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/assets/anim_1`).set({
      userId: ALICE_UID,
      name: "Walk Cycle",
      folder: "Animations",
      tags: "hero loop",
      elementCount: 1,
      elements: [{ c: 123, w: 0.02 }],
      frames: [
        { id: "f1", holdCount: 1, label: "Contact", elements: [{ c: 123, w: 0.02 }] },
        { id: "f2", holdCount: 2, label: "Pass", elements: [{ c: 456, w: 0.02 }] },
      ],
      fps: 12,
      transparentBg: true,
      pinned: true,
      bgArgb: 4294967295,
      defaultTrackerTagId: "tag_hero",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update on animated asset fields succeeds
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/assets/anim_1`).update({
      name: "Walk Cycle v2",
      fps: 24,
      transparentBg: false,
      pinned: false,
      updatedAt: updated,
    })
  );

  // Out-of-range FPS rejected
  await assertFails(
    alice.doc(`users/${ALICE_UID}/assets/anim_1`).update({
      fps: 120,
      updatedAt: updated,
    })
  );

  // Invalid type for transparentBg rejected
  await assertFails(
    alice.doc(`users/${ALICE_UID}/assets/anim_1`).update({
      transparentBg: "yes",
      updatedAt: updated,
    })
  );

  // Unknown ghost field rejected
  await assertFails(
    alice.doc(`users/${ALICE_UID}/assets/anim_bad`).set({
      userId: ALICE_UID,
      name: "Ghost",
      folder: "",
      tags: "",
      elementCount: 0,
      elements: [],
      isPinned: true, // forbidden key (canonical key is `pinned`)
      createdAt: created,
      updatedAt: created,
    })
  );
});
