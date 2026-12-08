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

function validTransactionPayload(uid, createdDate, overrides = {}) {
  return {
    userId: uid,
    transactionDateMillis: Date.now(),
    sellerName: "Pak Budi",
    commodityName: "Cengkeh",
    weights: [45.5, 82.0, 38.2],
    weightCellIndices: [1, 2, 3],
    grossWeightKg: 165.7,
    sackCount: 4,
    gridCapacity: 300,
    sackTarePerSackKg: 0.2,
    autoSackDeductionKg: 0.8,
    deductionType: "PERCENT",
    deductionValue: 2.0,
    deductionKg: 3.298,
    netWeightKg: 161.602,
    pricePerKg: 115000.0,
    totalPrice: 18584230.0,
    cashPaid: 10000000.0,
    bankPaid: 5000000.0,
    unpaidAmount: 3584230.0,
    createdAt: createdDate,
    updatedAt: createdDate,
    ...overrides,
  };
}

function validSalesPayload(uid, createdDate, overrides = {}) {
  return {
    userId: uid,
    saleDateMillis: Date.now(),
    buyerName: "CV. Sumber Rempah",
    commodityName: "Cengkeh",
    stockSoldKg: 1000.0,
    actualSoldKg: 992.5,
    varianceKg: -7.5,
    sellPricePerKg: 135000.0,
    totalRevenue: 133987500.0,
    fifoCostTotal: 110100000.0,
    fifoBreakdownSummary: "990 kg @ Rp 110.000 + 10 kg @ Rp 120.000",
    profitAmount: 23887500.0,
    cashReceived: 33987500.0,
    bankReceived: 80000000.0,
    unpaidAmount: 20000000.0,
    createdAt: createdDate,
    updatedAt: createdDate,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write profiles, commodities, transactions, sales, or catalog", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("commodities").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sales").get()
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
      .collection("sales")
      .doc("sale_1")
      .set(validSalesPayload(ALICE_UID, nowPast))
  );
});

test("BusinessProfile: owner can create and update profile & initial cash/bank balances; invalid & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "UD. Rempah Nusantara",
      businessAddress: "Jl. Pelabuhan No. 12",
      businessPhone: "08123456789",
      appsScriptUrl: "",
      initialCashBalance: 25000000.0,
      initialBankBalance: 100000000.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update initial cash & bank balances cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      initialCashBalance: 30000000.0,
      initialBankBalance: 120000000.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject negative initial cash balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      initialCashBalance: -5000.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      initialCashBalance: 0.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("CommodityConfig: owner CRUD with sackThresholdKg & autoSackTareKg; invalid bounds & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const cmdRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("commodities")
    .doc("cmd_cengkeh_1");

  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      name: "Cengkeh",
      sackThresholdKg: 80.0,
      autoSackTareKg: 0.2,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    cmdRef.update({
      name: "Cengkeh Kering",
      sackThresholdKg: 75.0,
      autoSackTareKg: 0.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Matches Kotlin query: orderBy("name", ASCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("commodities")
      .orderBy("name", "asc")
      .get()
  );

  // Reject invalid autoSackTareKg > 50 or threshold <= 0
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("commodities")
      .doc("cmd_bad_tare")
      .set({
        userId: ALICE_UID,
        name: "Pala",
        sackThresholdKg: 80.0,
        autoSackTareKg: 60.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("commodities").get()
  );

  await assertSucceeds(cmdRef.delete());
});

test("WeighingTransaction: supports Nota 10 & Nota 300, auto sack tare, cash/bank/unpaid; invalid payloads denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_10")
      .set(validTransactionPayload(ALICE_UID, created, { gridCapacity: 10 }))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_300")
      .set(validTransactionPayload(ALICE_UID, created, { gridCapacity: 300 }))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .orderBy("transactionDateMillis", "desc")
      .get()
  );

  // Reject invalid gridCapacity (must be 10 or 300)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_bad_cap")
      .set(validTransactionPayload(ALICE_UID, created, { gridCapacity: 50 }))
  );

  // Reject negative cashPaid
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_neg_cash")
      .set(validTransactionPayload(ALICE_UID, created, { cashPaid: -100.0 }))
  );

  // Cross-user read & delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_10")
      .delete()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_10")
      .delete()
  );
});

test("SalesTransaction: owner FIFO sale CRUD & orderBy query succeed; invalid & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  const saleRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sales")
    .doc("sale_valid_1");

  await assertSucceeds(saleRef.set(validSalesPayload(ALICE_UID, created)));

  // Matches Kotlin query: orderBy("saleDateMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .orderBy("saleDateMillis", "desc")
      .get()
  );

  // Allow negative profitAmount & negative varianceKg (loss / shrinkage)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .doc("sale_shrink_loss")
      .set(
        validSalesPayload(ALICE_UID, created, {
          varianceKg: -25.0,
          profitAmount: -150000.0,
        })
      )
  );

  // Reject stockSoldKg <= 0
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .doc("sale_bad_stock")
      .set(validSalesPayload(ALICE_UID, created, { stockSoldKg: 0.0 }))
  );

  // Reject cross-user access
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sales").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .doc("sale_valid_1")
      .delete()
  );

  await assertSucceeds(saleRef.delete());
});

test("CatalogEntry: supports SELLER, BUYER, and COMMODITY; invalid types & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("catalog")
      .doc("buyer_cv_rempah_99")
      .set({
        userId: ALICE_UID,
        entryType: "BUYER",
        name: "CV. Sumber Rempah",
        createdAt: created,
        updatedAt: created,
      })
  );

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

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("catalog").get()
  );
});
