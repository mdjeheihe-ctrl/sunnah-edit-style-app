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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/projects/proj_1`).set({
      userId: ALICE_UID,
      name: "Blocked",
      format: "LANDSCAPE_16_9",
      editingStyle: "DOCUMENTARY",
      quality: "HD_720P",
      language: "English",
      status: "DRAFT",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, list, update, and delete project & scenes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).set({
      userId: ALICE_UID,
      name: "History of Silk Road",
      topic: "Ancient trade networks",
      script: "Over two thousand years ago, caravans crossed the desert.",
      format: "LANDSCAPE_16_9",
      editingStyle: "DOCUMENTARY",
      quality: "HD_720P",
      language: "English",
      voiceoverDurationMs: 42000,
      bgMusicEnabled: true,
      voiceoverVolume: 1.0,
      bgMusicVolume: 0.25,
      sfxVolume: 0.7,
      audioDuckingAmount: 0.65,
      fadeInMs: 600,
      fadeOutMs: 1200,
      subtitlesEnabled: true,
      status: "DRAFT",
      currentStage: 1,
      sceneCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      status: "STORYBOARD_READY",
      sceneCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      orderIndex: 0,
      trackIndex: 0,
      title: "Desert Caravan",
      startMs: 0,
      endMs: 8000,
      narrationSegment: "Over two thousand years ago...",
      visualDescription: "Wide aerial shot of camels crossing golden dunes.",
      searchKeywords: "desert caravan aerial",
      recommendedAssetType: "STOCK_VIDEO",
      onScreenText: "2000 Years Ago",
      animationSuggestion: "KEN_BURNS",
      transitionSuggestion: "CROSSFADE",
      assetSource: "Unassigned",
      assetStatus: "PENDING",
      approved: false,
      volume: 0.2,
      muted: false,
      opacity: 1.0,
      speed: 1.0,
      cropScale: 1.0,
      textColorHex: "#FFFFFF",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`).update({
      approved: true,
      assetStatus: "PLACEHOLDER",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/subtitles/sub_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      startMs: 0,
      endMs: 4000,
      text: "Over two thousand years ago,",
      position: "BOTTOM",
      fontStyle: "CLEAN_SANS",
      fontSizeSp: 18,
      textColorHex: "#FFFFFF",
      bgColorHex: "#CC0B0D11",
      highlightWord: "thousand",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/media/media_1`).set({
      userId: ALICE_UID,
      title: "Voiceover.mp3",
      uri: "content://media/audio/12",
      assetType: "AUDIO",
      mimeType: "audio/mpeg",
      durationMs: 42000,
      width: 0,
      height: 0,
      sizeBytes: 512000,
      source: "User Upload",
      license: "User Owned",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/exports/exp_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      projectName: "History of Silk Road",
      format: "LANDSCAPE_16_9",
      quality: "HD_720P",
      durationMs: 42000,
      sizeBytes: 0,
      status: "QUEUED",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user access and invalid mutations are rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const now = new Date(Date.now() - 5000);
    await ctx.firestore().doc(`users/${BOB_UID}/projects/bob_proj`).set({
      userId: BOB_UID,
      name: "Bob Secret",
      format: "PORTRAIT_9_16",
      editingStyle: "DYNAMIC_YOUTUBE",
      quality: "FHD_1080P",
      language: "English",
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/projects`).get());
  await assertFails(
    aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).update({ name: "Hijack" })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/bad_proj`).set({
      userId: ALICE_UID,
      name: "Ghost Field",
      format: "LANDSCAPE_16_9",
      editingStyle: "DOCUMENTARY",
      quality: "HD_720P",
      language: "English",
      status: "DRAFT",
      isAdmin: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/future_proj`).set({
      userId: ALICE_UID,
      name: "Future",
      format: "LANDSCAPE_16_9",
      editingStyle: "DOCUMENTARY",
      quality: "HD_720P",
      language: "English",
      status: "DRAFT",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
