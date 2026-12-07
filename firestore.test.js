const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated users are denied on profiles, videos, and watchHistory", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchHistory").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").set({
      userId: ALICE_UID,
      title: "Unauthorized Video",
      description: "",
      storageKey: "users/alice/videos/v1.mp4",
      fileSizeBytes: 1024,
      durationMs: 5000,
      format: "MP4",
      resolutionLabel: "1080p",
      needsConversion: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile CRUD enforces ownership, bounds, and immutable fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Create valid profile (photoUrl optional omitted)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Update displayName succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Studio",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Admin",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Bob" }));
});

test("Video library CRUD enforces schema, immutability, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Create MP4 video without optional thumbnailKey
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").set({
      userId: ALICE_UID,
      title: "Studio Demo Reel",
      description: "Final color grade cut",
      storageKey: "users/alice/videos/vid_1.mp4",
      fileSizeBytes: 24500000,
      durationMs: 125000,
      format: "MP4",
      resolutionLabel: "1080p",
      needsConversion: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Create MKV video with thumbnailKey and needsConversion = true
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_2").set({
      userId: ALICE_UID,
      title: "Raw Camera Capture",
      description: "",
      storageKey: "users/alice/videos/vid_2.mkv",
      thumbnailKey: "users/alice/thumbnails/vid_2.jpg",
      fileSizeBytes: 51200000,
      durationMs: 300000,
      format: "MKV",
      resolutionLabel: "4K",
      needsConversion: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // List own videos succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("videos").get());

  // Partial update title & description succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").update({
      title: "Studio Demo Reel v2",
      description: "Updated audio mix",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject storageKey tampering on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").update({
      storageKey: "users/bob/videos/hijack.mp4",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' inside document body on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_3").set({
      id: "vid_3",
      userId: ALICE_UID,
      title: "Bad ID Field",
      description: "",
      storageKey: "users/alice/videos/vid_3.mp4",
      fileSizeBytes: 1000,
      durationMs: 1000,
      format: "MP4",
      resolutionLabel: "720p",
      needsConversion: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_future").set({
      userId: ALICE_UID,
      title: "Future Video",
      description: "",
      storageKey: "users/alice/videos/future.mp4",
      fileSizeBytes: 1000,
      durationMs: 1000,
      format: "MP4",
      resolutionLabel: "720p",
      needsConversion: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_1").delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("videos").doc("vid_2").delete());
});

test("Watch history CRUD enforces videoId match, bounds, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("vid_1").set({
      userId: ALICE_UID,
      videoId: "vid_1",
      videoTitle: "Studio Demo Reel",
      playbackPositionMs: 42000,
      durationMs: 125000,
      completed: false,
      lastWatchedAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Update progress to completed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("vid_1").update({
      playbackPositionMs: 123000,
      completed: true,
      lastWatchedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mismatched videoId vs document key
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("vid_other").set({
      userId: ALICE_UID,
      videoId: "vid_1",
      videoTitle: "Mismatch",
      playbackPositionMs: 1000,
      durationMs: 10000,
      completed: false,
      lastWatchedAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject negative playback position
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("vid_1").update({
      playbackPositionMs: -10,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchHistory").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("vid_1").delete());
});
