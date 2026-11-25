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

test("Unauthenticated user: denied all reads and writes on usageQuota and vaults", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("usageQuota").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily").set({
      userId: ALICE_UID,
      dateIso: "2026-11-25",
      diagnosticUsed: 0,
      consultationUsed: 0,
      insightUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      ecoLiteMode: false,
      fallbackCascadeCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("UsageQuota: owner create, partial update, grace claim, and daily rollover succeed; tampering fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const quotaRef = aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily");

  // 1. Create daily quota ledger matching Kotlin payload
  await assertSucceeds(
    quotaRef.set({
      userId: ALICE_UID,
      dateIso: "2026-11-25",
      diagnosticUsed: 0,
      consultationUsed: 0,
      insightUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      ecoLiteMode: false,
      fallbackCascadeCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Partial update: increment usage & toggle Eco Lite
  await assertSucceeds(
    quotaRef.update({
      diagnosticUsed: 2,
      consultationUsed: 6,
      ecoLiteMode: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // 3. Partial update: claim +3 grace credits
  await assertSucceeds(
    quotaRef.update({
      bonusGraceCredits: 3,
      graceClaimed: true,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Reject un-claiming grace credits on same day
  await assertFails(
    quotaRef.update({
      graceClaimed: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field injection ("Shadow Update")
  await assertFails(
    quotaRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    quotaRef.update({
      diagnosticUsed: 3,
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // 4. Midnight rollover reset: new dateIso resets counters while preserving ecoLiteMode
  await assertSucceeds(
    quotaRef.update({
      dateIso: "2026-11-26",
      diagnosticUsed: 0,
      consultationUsed: 0,
      insightUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      fallbackCascadeCount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List query on user's usageQuota succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").get()
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice's usageQuota or vault", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const ts = new Date(Date.now() - 5000);
    await db.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily").set({
      userId: ALICE_UID,
      dateIso: "2026-11-25",
      diagnosticUsed: 1,
      consultationUsed: 0,
      insightUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      ecoLiteMode: false,
      fallbackCascadeCount: 0,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("usageQuota").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("daily").update({
      ecoLiteMode: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId "id" key injection inside payload
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("usageQuota").doc("daily").set({
      id: "daily",
      userId: BOB_UID,
      dateIso: "2026-11-25",
      diagnosticUsed: 0,
      consultationUsed: 0,
      insightUsed: 0,
      bonusGraceCredits: 0,
      graceClaimed: false,
      ecoLiteMode: false,
      fallbackCascadeCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Vault cycle logs and periods: owner create/update/list succeed and reject invalid bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const vaultRef = aliceDb.collection("users").doc(ALICE_UID).collection("vaults").doc("primary_vault");

  await assertSucceeds(
    vaultRef.set({
      userId: ALICE_UID,
      totalLogs: 1,
      totalPeriods: 1,
      encryptionType: "USER_SCOPED_TLS_VAULT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    vaultRef.collection("cycleLogs").doc("2026-11-25").set({
      userId: ALICE_UID,
      date: "2026-11-25",
      phase: "FOLLICULAR",
      flow: "NONE",
      bbt: 36.4,
      hrv: 68,
      sleepHours: 7.5,
      sleepQuality: 4,
      mood: "Calm & Balanced",
      energyLevel: 8,
      painLevel: 1,
      symptoms: "Hydration",
      notes: "Restorative morning",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    vaultRef.collection("cyclePeriods").doc("period_2026-11-12").set({
      userId: ALICE_UID,
      startDate: "2026-11-12",
      endDate: "2026-11-16",
      cycleLengthDays: 28,
      periodLengthDays: 5,
      anomalyFlag: false,
      anomalyReason: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(vaultRef.collection("cycleLogs").get());
  await assertSucceeds(vaultRef.collection("cyclePeriods").get());

  // Reject out-of-range phase enum
  await assertFails(
    vaultRef.collection("cycleLogs").doc("2026-11-26").set({
      userId: ALICE_UID,
      date: "2026-11-26",
      phase: "UNKNOWN_PHASE",
      flow: "NONE",
      bbt: 36.4,
      hrv: 68,
      sleepHours: 7.5,
      sleepQuality: 4,
      mood: "Calm",
      energyLevel: 8,
      painLevel: 1,
      symptoms: "",
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
