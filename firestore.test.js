const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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

function validTransactionPayload(uid, createdDate) {
  return {
    userId: uid,
    transactionDateMillis: Date.now(),
    sellerName: "Pak Budi",
    commodityName: "Cengkeh",
    weights: [45.5, 82.0, 38.2],
    weightCellIndices: [1, 2, 3],
    grossWeightKg: 165.7,
    sackCount: 4,
    deductionType: "PERCENT",
    deductionValue: 2.0,
    deductionKg: 3.314,
    netWeightKg: 162.386,
    pricePerKg: 115000.0,
    totalPrice: 18674390.0,
    createdAt: createdDate,
    updatedAt: createdDate,
  };
}

test("Unauthenticated user cannot read or write profiles, transactions, or catalog", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(validTransactionPayload(ALICE_UID, nowPast))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("catalog")
      .doc("seller_budi")
      .set({
        userId: ALICE_UID,
        entryType: "SELLER",
        name: "Pak Budi",
        createdAt: nowPast,
        updatedAt: nowPast,
      })
  );
});

test("BusinessProfile: owner can create and partially update; cross-user and tampered writes denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Valid create matching NotaRepository.saveBusinessProfile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "UD. Rempah Nusantara",
      businessAddress: "Jl. Pelabuhan No. 12",
      businessPhone: "08123456789",
      appsScriptUrl: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update preserving createdAt & userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      businessName: "UD. Rempah Nusantara Jaya",
      businessAddress: "Jl. Pelabuhan No. 12A",
      businessPhone: "081234567890",
      appsScriptUrl: "https://script.google.com/macros/s/demo/exec",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read & write (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      businessName: "Dibajak",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("WeighingTransaction: owner CRUD and orderBy query succeed; invalid payloads & cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid Kotlin create payload (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_valid_1")
      .set(validTransactionPayload(ALICE_UID, created))
  );

  // Matches Kotlin query: orderBy("transactionDateMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .orderBy("transactionDateMillis", "desc")
      .get()
  );

  // Reject extra @DocumentId `id` field inside document body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_bad_id")
      .set({
        id: "tx_bad_id",
        ...validTransactionPayload(ALICE_UID, created),
      })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_future")
      .set(validTransactionPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Reject invalid deductionType enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_bad_enum")
      .set({
        ...validTransactionPayload(ALICE_UID, created),
        deductionType: "INVALID",
      })
  );

  // Reject empty weights list
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_empty_weights")
      .set({
        ...validTransactionPayload(ALICE_UID, created),
        weights: [],
        weightCellIndices: [],
      })
  );

  // Reject cross-user list, get, delete
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_valid_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_valid_1")
      .delete()
  );

  // Owner can delete own transaction
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_valid_1")
      .delete()
  );
});

test("CatalogEntry: owner can create and list sellers/commodities; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("catalog")
      .doc("seller_pak_budi_1a2b")
      .set({
        userId: ALICE_UID,
        entryType: "SELLER",
        name: "Pak Budi",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("catalog").get()
  );

  // Invalid entryType rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("catalog")
      .doc("bad_type")
      .set({
        userId: ALICE_UID,
        entryType: "UNKNOWN",
        name: "Test",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user read rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("catalog").get()
  );
});
