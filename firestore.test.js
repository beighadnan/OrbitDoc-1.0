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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice",
    autoSharpenOnCapture: true,
    defaultTargetKb: 50,
    useDarkTheme: false,
    workerUrl: "https://deblur.example.workers.dev",
    syncedDocCount: 1,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDoc(uid, ts) {
  return {
    userId: uid,
    title: "SSC Form 2026",
    dateLabel: "29 Dec 2026",
    pageCount: 2,
    sharpnessScore: 92,
    filterName: "MAGIC",
    totalBytes: 48200,
    extractedText: "Name: Aarav Sharma",
    folderTag: "Exams",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRecipe(uid, ts) {
  return {
    userId: uid,
    name: "KYC Clean 1MB",
    removeShadow: true,
    inkBoost: true,
    watermarkText: "FOR KYC ONLY",
    maxTotalMb: 1.0,
    targetDpi: 300,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recipes").get());
});

test("Owner can create, update, and reject ghost fields or future timestamps on profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultTargetKb: 100,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Cannot list all users (anti-scraping)
  await assertFails(aliceDb.collection("users").get());
  // Reject non-HTTPS workerUrl
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      workerUrl: "http://insecure.example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultTargetKb: 80,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  // Reject shadow/ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's documents and recipes", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts));
    await db.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set(validDoc(ALICE_UID, ts));
    await db.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_1").set(validRecipe(ALICE_UID, ts));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").update({ title: "Hijacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recipes").get());
});

test("Owner document and recipe CRUD mirrors Kotlin repository payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const docsRef = aliceDb.collection("users").doc(ALICE_UID).collection("documents");
  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("recipes");

  await assertSucceeds(docsRef.doc("local_1").set(validDoc(ALICE_UID, ts)));
  await assertSucceeds(docsRef.orderBy("updatedAt", "desc").limit(100).get());
  await assertSucceeds(
    docsRef.doc("local_1").update({
      title: "SSC Form Updated",
      sharpnessScore: 95,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject @DocumentId field inside payload
  await assertFails(docsRef.doc("local_2").set({ ...validDoc(ALICE_UID, ts), id: "local_2" }));
  // Reject immutable createdAt modification
  await assertFails(
    docsRef.doc("local_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Recipes
  await assertSucceeds(recRef.doc("recipe_1").set(validRecipe(ALICE_UID, ts)));
  await assertSucceeds(recRef.orderBy("updatedAt", "desc").limit(50).get());
  await assertSucceeds(recRef.doc("recipe_1").delete());
});
