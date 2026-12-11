const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_123";
const BOB_UID = "bob_student_456";
const ADMIN_UID = "admin_user_789";
const ADMIN_EMAIL = "cephasamuyao@gmail.com";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("documents").get());
  await assertFails(unauthDb.collection("system_settings").doc("global").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@uni.edu",
      displayName: "Alice",
      role: "student",
      accountStatus: "active",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Student registration & profile creation enforces student role and rejects privilege escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@uni.edu",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Valid student creation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@uni.edu",
      displayName: "Alice Student",
      role: "student",
      accountStatus: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-promotion to admin on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject self-creating an admin account
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@uni.edu",
      displayName: "Bob",
      role: "admin",
      accountStatus: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject shadow field on user_profiles
  await assertFails(
    aliceDb.collection("user_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Student",
      institution: "State University",
      academicLevel: "Undergraduate",
      bio: "CS Major",
      totalDocumentsProcessed: 0,
      totalWordsProcessed: 0,
      dailyWordsUsed: 0,
      monthlyWordsUsed: 0,
      lastUsageDate: "2026-12-11",
      lastUsageMonth: "2026-12",
      ghostAdminFlag: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid profile create without null photoUrl
  await assertSucceeds(
    aliceDb.collection("user_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Student",
      institution: "State University",
      academicLevel: "Undergraduate",
      bio: "CS Major",
      totalDocumentsProcessed: 0,
      totalWordsProcessed: 0,
      dailyWordsUsed: 0,
      monthlyWordsUsed: 0,
      lastUsageDate: "2026-12-11",
      lastUsageMonth: "2026-12",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Student documents are strictly isolated per user and reject @DocumentId field leakage", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("documents").doc("doc_1").set({
      userId: ALICE_UID,
      title: "Ethics Essay",
      toolType: "HUMANIZER",
      originalText: "Artificial intelligence is transforming education.",
      improvedText: "AI is reshaping modern classrooms.",
      wordCount: 6,
      characterCount: 52,
      sourceFormat: "TEXT",
      styleOption: "Academic",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject unexpected 'id' key when @DocumentId is used
  await assertFails(
    aliceDb.collection("documents").doc("doc_2").set({
      id: "doc_2",
      userId: ALICE_UID,
      title: "Bad Doc",
      toolType: "HUMANIZER",
      originalText: "Sample",
      improvedText: "Sample",
      wordCount: 1,
      characterCount: 6,
      sourceFormat: "TEXT",
      styleOption: "Formal",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds for owner
  await assertSucceeds(
    aliceDb.collection("documents").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list query fails for student
  await assertFails(aliceDb.collection("documents").get());

  // Cross-user read, update, delete denied
  await assertFails(bobDb.collection("documents").doc("doc_1").get());
  await assertFails(
    bobDb.collection("documents").doc("doc_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("documents").doc("doc_1").delete());

  // Owner partial update succeeds, immutable createdAt change fails
  await assertSucceeds(
    aliceDb.collection("documents").doc("doc_1").update({
      title: "Ethics Essay v2",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("documents").doc("doc_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Subscriptions and system settings protect against student tampering and allow verified admin management", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const verifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Student can initialize FREE subscription for self
  await assertSucceeds(
    aliceDb.collection("subscriptions").doc(ALICE_UID).set({
      userId: ALICE_UID,
      planTier: "FREE",
      status: "ACTIVE",
      dailyWordLimit: 1500,
      monthlyWordLimit: 25000,
      maxDocuments: 25,
      enabledTools: ["HUMANIZER", "ANALYZER", "PARAPHRASER", "GRAMMAR", "ACADEMIC", "SUMMARIZER"],
      durationDays: 30,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Student cannot upgrade own subscription to PREMIUM
  await assertFails(
    aliceDb.collection("subscriptions").doc(ALICE_UID).update({
      planTier: "PREMIUM",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Spoofed unverified email admin cannot write system_settings
  await assertFails(
    spoofedAdminDb.collection("system_settings").doc("global").set({
      freeDailyWordLimit: 1500,
      freeMonthlyWordLimit: 25000,
      freeMaxDocuments: 25,
      freeEnabledTools: ["HUMANIZER", "ANALYZER", "PARAPHRASER", "GRAMMAR", "ACADEMIC", "SUMMARIZER"],
      premiumDailyWordLimit: 20000,
      premiumMonthlyWordLimit: 300000,
      premiumMaxDocuments: 500,
      premiumEnabledTools: ["HUMANIZER", "ANALYZER", "PARAPHRASER", "GRAMMAR", "ACADEMIC", "SUMMARIZER"],
      premiumDurationDays: 30,
      maxDocumentChars: 50000,
      paymentsEnabled: false,
      paymentGatewayLabel: "Not Configured",
      maintenanceNotice: "",
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );

  // Verified admin can write system_settings and upgrade Alice to PREMIUM
  await assertSucceeds(
    verifiedAdminDb.collection("system_settings").doc("global").set({
      freeDailyWordLimit: 1500,
      freeMonthlyWordLimit: 25000,
      freeMaxDocuments: 25,
      freeEnabledTools: ["HUMANIZER", "ANALYZER", "PARAPHRASER", "GRAMMAR", "ACADEMIC", "SUMMARIZER"],
      premiumDailyWordLimit: 20000,
      premiumMonthlyWordLimit: 300000,
      premiumMaxDocuments: 500,
      premiumEnabledTools: ["HUMANIZER", "ANALYZER", "PARAPHRASER", "GRAMMAR", "ACADEMIC", "SUMMARIZER"],
      premiumDurationDays: 30,
      maxDocumentChars: 50000,
      paymentsEnabled: false,
      paymentGatewayLabel: "Not Configured",
      maintenanceNotice: "",
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );

  // Student can read system_settings/global
  await assertSucceeds(aliceDb.collection("system_settings").doc("global").get());

  // Admin can upgrade student subscription
  await assertSucceeds(
    verifiedAdminDb.collection("subscriptions").doc(ALICE_UID).update({
      planTier: "PREMIUM",
      dailyWordLimit: 20000,
      monthlyWordLimit: 300000,
      maxDocuments: 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Granted /admins/{uid} document unlocks admin actions without bootstrapped email claim", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@uni.edu",
      grantedBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 5000),
    });
  });

  const bobAdminDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobAdminDb.collection("users").get());
});

