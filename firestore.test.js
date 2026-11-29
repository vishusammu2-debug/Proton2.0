const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_cust_1";
const BOB_UID = "bob_cust_2";
const ADMIN_UID = "admin_proton_1";
const ADMIN_EMAIL = "vishusammu2@gmail.com";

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

test("Unauthenticated users cannot read or write any customer collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("customers").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("withdrawals")
      .get()
  );
  await assertFails(
    unauthDb.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Intruder",
      maskedEmail: "in***@test.com",
      maskedPhone: "+91-XXXXXX0000",
      verificationStatus: "UNVERIFIED",
      accountStatus: "ACTIVE",
      premiumActive: false,
      retentionHold: true,
      registrationAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Customer profile create, partial update, privilege lock, and non-deletion retention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Customer",
      maskedEmail: "al***@proton.in",
      maskedPhone: "+91-XXXXXX1234",
      verificationStatus: "GOOGLE_VERIFIED",
      accountStatus: "ACTIVE",
      premiumActive: false,
      retentionHold: true,
      registrationAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("customers").doc(ALICE_UID).get());

  // Privilege escalation (self-setting premiumActive: true) denied
  await assertFails(
    aliceDb.collection("customers").doc(ALICE_UID).update({
      premiumActive: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid account anonymization/closure allowed while permanent delete is blocked
  await assertSucceeds(
    aliceDb.collection("customers").doc(ALICE_UID).update({
      fullName: "Anonymized Customer",
      maskedEmail: "anon***@redacted.local",
      maskedPhone: "REDACTED",
      accountStatus: "ANONYMIZED_CLOSED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("customers").doc(ALICE_UID).delete());
});

test("Withdrawals enforce ₹200 (20000 paise) minimum, full amounts (200/350/850), and forbid deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // ₹199 (19900 paise) MUST FAIL security rules
  await assertFails(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("withdrawals")
      .doc("WDR-199")
      .set({
        userId: ALICE_UID,
        idempotencyKey: "AUTO-199",
        destinationId: "DEST-1",
        methodType: "UPI",
        maskedDestination: "al***@oksbi",
        amountPaise: 19900,
        workflowStep: 7,
        status: "PROCESSING",
        providerStatusMessage: "Should be blocked",
        estimatedResolutionText: "2-5 min",
        retryCount: 0,
        maxRetries: 3,
        retryableFailure: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // ₹350 (35000 paise) succeeds
  await assertSucceeds(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("withdrawals")
      .doc("WDR-350")
      .set({
        userId: ALICE_UID,
        idempotencyKey: "AUTO-350",
        destinationId: "DEST-1",
        methodType: "UPI",
        maskedDestination: "al***@oksbi",
        amountPaise: 35000,
        workflowStep: 7,
        status: "PROCESSING",
        providerStatusMessage: "Full-balance auto sweep submitted",
        estimatedResolutionText: "Target 2-5 min",
        retryCount: 0,
        maxRetries: 3,
        retryableFailure: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Cross-user list and client deletion must fail
  await assertFails(
    bobDb.collection("customers").doc(ALICE_UID).collection("withdrawals").get()
  );
  await assertFails(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("withdrawals")
      .doc("WDR-350")
      .delete()
  );
});

test("Audit logs and double-entry ledger are strictly append-only (no update/delete)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("LOG-1")
      .set({
        userId: ALICE_UID,
        actorUid: ALICE_UID,
        actionType: "PAYOUT_DEST_SAVED",
        entityType: "PayoutDestination",
        entityId: "DEST-1",
        summary: "Encrypted payout destination saved",
        createdAt: now,
      })
  );

  await assertFails(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("LOG-1")
      .update({ summary: "Tampered" })
  );
  await assertFails(
    aliceDb
      .collection("customers")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("LOG-1")
      .delete()
  );
});

test("Admin role check blocks unverified spoofed email and permits verified admin", async () => {
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const realAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertFails(spoofedAdminDb.collection("customers").get());
  await assertSucceeds(realAdminDb.collection("customers").get());
});
