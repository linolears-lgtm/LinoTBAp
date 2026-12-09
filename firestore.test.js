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

  // Update initial cash & bank balances + Admin PIN hash/salt cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      initialCashBalance: 30000000.0,
      initialBankBalance: 120000000.0,
      adminPinHash: "a1b2c3d4e5f60708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20",
      adminPinSalt: "0102030405060708090a0b0c0d0e0f10",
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
      .doc("tx_nota_30")
      .set(validTransactionPayload(ALICE_UID, created, { gridCapacity: 30 }))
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

  // Allow sales attached with Nota 300 weighing grid & deductions
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .doc("sale_with_nota300")
      .set(
        validSalesPayload(ALICE_UID, created, {
          weights: [50.0, 52.5, 48.0],
          weightCellIndices: [1, 2, 3],
          grossWeightKg: 150.5,
          sackCount: 3,
          sackTarePerSackKg: 0.2,
          autoSackDeductionKg: 0.6,
          deductionType: "PERCENT",
          deductionValue: 1.0,
          deductionKg: 1.499,
          actualSoldKg: 148.401,
          stockSoldKg: 150.0,
          varianceKg: -1.599,
        })
      )
  );

  // Reject mismatched weightCellIndices length on sales
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sales")
      .doc("sale_bad_weights")
      .set(
        validSalesPayload(ALICE_UID, created, {
          weights: [50.0, 52.5],
          weightCellIndices: [1],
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

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("catalog")
      .doc("expense_gaji_karyawan_a")
      .set({
        userId: ALICE_UID,
        entryType: "EXPENSE_CATEGORY",
        name: "Gaji Karyawan-A",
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

test("CustomerContact: owner CRUD for SUPPLIER & BUYER with initial balances; invalid & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );

  const contactRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("contacts")
    .doc("contact_supplier_1");

  await assertSucceeds(
    contactRef.set({
      userId: ALICE_UID,
      contactType: "SUPPLIER",
      name: "Pak Hasan",
      address: "Desa Sukamaju",
      phone: "081234567890",
      initialReceivable: 1500000.0,
      initialPayable: 500000.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    contactRef.update({
      contactType: "SUPPLIER",
      name: "Pak Hasan Jaya",
      address: "Desa Sukamaju RT 02",
      phone: "081299998888",
      initialReceivable: 1000000.0,
      initialPayable: 0.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Matches Kotlin query: orderBy("name", ASCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .orderBy("name", "asc")
      .get()
  );

  // Reject negative initialReceivable
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_bad_rec")
      .set({
        userId: ALICE_UID,
        contactType: "BUYER",
        name: "Toko Maju",
        address: "",
        phone: "",
        initialReceivable: -1000.0,
        initialPayable: 0.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid contactType
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_bad_type")
      .set({
        userId: ALICE_UID,
        contactType: "OTHER",
        name: "Test",
        address: "",
        phone: "",
        initialReceivable: 0.0,
        initialPayable: 0.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_supplier_1")
      .delete()
  );

  await assertSucceeds(contactRef.delete());
});

test("DebtLedgerEntry: owner CRUD for kasbon & settlements with CASH/BANK; invalid & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("debtEntries").get()
  );

  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("debtEntries")
    .doc("debt_entry_1");

  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      contactType: "SUPPLIER",
      contactName: "Pak Hasan",
      entryType: "GIVE_KASBON",
      paymentMethod: "CASH",
      amount: 500000.0,
      entryDateMillis: Date.now(),
      note: "Panjar panen cengkeh",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Matches Kotlin query: orderBy("entryDateMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .orderBy("entryDateMillis", "desc")
      .get()
  );

  // Reject amount <= 0
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .doc("debt_bad_amt")
      .set({
        userId: ALICE_UID,
        contactType: "BUYER",
        contactName: "CV. Sumber Rempah",
        entryType: "RECEIVE_RECEIVABLE",
        paymentMethod: "BANK",
        amount: 0.0,
        entryDateMillis: Date.now(),
        note: "",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid entryType
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .doc("debt_bad_type")
      .set({
        userId: ALICE_UID,
        contactType: "BUYER",
        contactName: "CV. Sumber Rempah",
        entryType: "UNKNOWN_MOVE",
        paymentMethod: "BANK",
        amount: 100000.0,
        entryDateMillis: Date.now(),
        note: "",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("debtEntries").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .doc("debt_entry_1")
      .delete()
  );

  await assertSucceeds(entryRef.delete());
});

test("DeviceAccess: owner CRUD for ADMIN & STAFF_NOTA_30 devices; invalid role & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );

  const devRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("devices")
    .doc("dev_karyawan_01");

  await assertSucceeds(
    devRef.set({
      userId: ALICE_UID,
      deviceId: "dev_karyawan_01",
      deviceName: "HP Timbang Gudang 1",
      role: "STAFF_NOTA_30",
      lastActiveMillis: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    devRef.update({
      deviceName: "HP Karyawan Timbang 300",
      role: "STAFF_NOTA_30_300",
      lastActiveMillis: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    devRef.update({
      deviceName: "HP Karyawan Depan",
      role: "ADMIN",
      lastActiveMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Matches Kotlin query: orderBy("lastActiveMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .orderBy("lastActiveMillis", "desc")
      .get()
  );

  // Reject invalid role
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .doc("dev_bad_role")
      .set({
        userId: ALICE_UID,
        deviceId: "dev_bad_role",
        deviceName: "HP Test",
        role: "SUPERUSER",
        lastActiveMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .doc("dev_karyawan_01")
      .delete()
  );

  await assertSucceeds(devRef.delete());
});

test("WeighingDraft: owner CRUD & orderBy query succeed; invalid bounds & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("weighingDrafts").get()
  );

  const draftRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("weighingDrafts")
    .doc("draft_nota300_01");

  const validDraft = {
    userId: ALICE_UID,
    weighingDateMillis: Date.now(),
    partyName: "Pak Rahman",
    commodityName: "Cengkeh",
    note: "Truk DD 1234 AB",
    weights: [48.5, 52.0, 61.5],
    weightCellIndices: [1, 2, 3],
    grossWeightKg: 162.0,
    sackCount: 3,
    sackTarePerSackKg: 0.2,
    autoSackDeductionKg: 0.6,
    netAfterSackKg: 161.4,
    createdByDeviceId: "dev_karyawan_01",
    createdByDeviceName: "Tablet Timbangan 1",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(draftRef.set(validDraft));

  // Matches Kotlin query: orderBy("weighingDateMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .orderBy("weighingDateMillis", "desc")
      .get()
  );

  // Reject blank partyName (required by user confirmation)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_blank_party")
      .set({ ...validDraft, partyName: "" })
  );

  // Reject mismatched weightCellIndices length
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_bad_indices")
      .set({ ...validDraft, weightCellIndices: [1, 2] })
  );

  // Reject ghost price field on draft
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_ghost_price")
      .set({ ...validDraft, pricePerKg: 120000 })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("weighingDrafts").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_nota300_01")
      .delete()
  );

  // Owner (Admin finalize) delete succeeds
  await assertSucceeds(draftRef.delete());
});

test("ExpenseEntry: owner CRUD & orderBy query succeed; invalid bounds & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("expenses").get()
  );

  const expRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("expenses")
    .doc("exp_01");

  const validExpense = {
    userId: ALICE_UID,
    expenseDateMillis: Date.now(),
    categoryName: "Gaji Karyawan-A",
    amount: 750000.0,
    paymentMethod: "CASH",
    note: "Gaji mingguan",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(expRef.set(validExpense));

  await assertSucceeds(
    expRef.update({
      categoryName: "Beli Bensin",
      amount: 150000.0,
      paymentMethod: "BANK",
      note: "Solar truk angkut",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Matches Kotlin query: orderBy("expenseDateMillis", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .orderBy("expenseDateMillis", "desc")
      .get()
  );

  // Reject amount <= 0
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_zero")
      .set({ ...validExpense, amount: 0.0 })
  );

  // Reject empty categoryName
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_blank_cat")
      .set({ ...validExpense, categoryName: "" })
  );

  // Reject invalid paymentMethod
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_bad_method")
      .set({ ...validExpense, paymentMethod: "EWALLET" })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_ghost")
      .set({ ...validExpense, approvedBy: "admin" })
  );

  // Cross-user denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("expenses").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_01")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(expRef.delete());
});

test("CashJournalEntry: owner CRUD for transfers, capital, draws & adjustments; invalid & cross-user denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cashJournals").get()
  );

  const journalRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cashJournals")
    .doc("cj_transfer_01");

  const validTransfer = {
    userId: ALICE_UID,
    entryDateMillis: Date.now(),
    entryType: "BANK_TO_CASH",
    account: "BOTH",
    amount: 5000000.0,
    note: "Tarik ATM untuk kas gudang",
    createdAt: created,
    updatedAt: created,
  };

  await assertSucceeds(journalRef.set(validTransfer));

  await assertSucceeds(
    journalRef.update({
      entryType: "CAPITAL_IN",
      account: "BANK",
      amount: 10000000.0,
      note: "Setor modal tambahan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .orderBy("entryDateMillis", "desc")
      .get()
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .doc("cj_bad_transfer_acct")
      .set({ ...validTransfer, account: "CASH" })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .doc("cj_bad_cap_acct")
      .set({ ...validTransfer, entryType: "CAPITAL_IN", account: "BOTH" })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .doc("cj_zero_amt")
      .set({ ...validTransfer, amount: 0.0 })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .doc("cj_ghost")
      .set({ ...validTransfer, fee: 6500.0 })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cashJournals").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cashJournals")
      .doc("cj_transfer_01")
      .delete()
  );

  await assertSucceeds(journalRef.delete());
});



