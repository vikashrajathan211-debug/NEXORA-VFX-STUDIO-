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

function validProjectPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 10000);
  return {
    userId: uid,
    name: "Sci-Fi Trailer Cut",
    projectType: "VFX_COMPOSITING",
    aspectRatio: "16:9",
    width: 1920,
    height: 1080,
    fps: 24,
    clipCount: 8,
    assetCount: 5,
    durationMs: 42000,
    fileSizeBytes: 2048576,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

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

test("Unauthenticated users cannot read or write synced projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj-1").set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, list, partially update, and delete valid project metadata", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj-1");

  await assertSucceeds(ref.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertSucceeds(
    ref.update({
      name: "Sci-Fi Trailer v2",
      clipCount: 12,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(ref.delete());
});

test("Cross-user access to another user's projects is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("projects").doc("bob-proj").set(validProjectPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob-proj").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob-proj").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob-proj").delete());
});

test("Rejects @DocumentId id key, shadow fields, invalid enums, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  // Extra @DocumentId "id" field forbidden
  await assertFails(col.doc("proj-id").set(validProjectPayload(ALICE_UID, { id: "proj-id" })));
  // Shadow field forbidden
  await assertFails(col.doc("proj-shadow").set(validProjectPayload(ALICE_UID, { isAdmin: true })));
  // Invalid projectType enum forbidden
  await assertFails(col.doc("proj-enum").set(validProjectPayload(ALICE_UID, { projectType: "UNKNOWN_TYPE" })));
  // Spoofed owner userId forbidden
  await assertFails(col.doc("proj-spoof").set(validProjectPayload(BOB_UID)));
  // Future timestamp rejected
  await assertFails(col.doc("proj-future").set(validProjectPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })));
  // Oversized name rejected
  await assertFails(col.doc("proj-big").set(validProjectPayload(ALICE_UID, { name: "x".repeat(121) })));
  // Invalid doc ID rejected
  await assertFails(col.doc("bad id with spaces").set(validProjectPayload(ALICE_UID)));

  // Immutable createdAt and userId cannot be changed on update
  await assertSucceeds(col.doc("proj-upd").set(validProjectPayload(ALICE_UID)));
  await assertFails(
    col.doc("proj-upd").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    col.doc("proj-upd").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
