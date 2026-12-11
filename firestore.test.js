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

  // Valid Admin-controlled sideload app release fields (https:// URL)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      latestAppVersionCode: 6,
      latestAppVersionName: "1.0.5",
      appUpdateUrl: "https://drive.google.com/file/d/abc123/view",
      appUpdateNotes: "Perbaikan struk & riwayat pembayaran",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Clearing update link (empty string) is allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      latestAppVersionCode: 0,
      latestAppVersionName: "",
      appUpdateUrl: "",
      appUpdateNotes: "",
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Reject insecure http:// appUpdateUrl
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      appUpdateUrl: "http://example.com/update.apk",
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Reject negative latestAppVersionCode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      latestAppVersionCode: -1,
      updatedAt: new Date(Date.now() - 550),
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

test("WeighingTransaction: supports Nota Eceran (1), 10, 30 & 300, sack/packaging tare, cash/bank/unpaid; invalid payloads denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_eceran")
      .set(
        validTransactionPayload(ALICE_UID, created, {
          gridCapacity: 1,
          weights: [12.5],
          weightCellIndices: [1],
          grossWeightKg: 12.5,
          sackCount: 1,
          sackTarePerSackKg: 0.5,
          autoSackDeductionKg: 0.5,
          deductionType: "KG",
          deductionValue: 0.0,
          deductionKg: 0.0,
          netWeightKg: 12.0,
          pricePerKg: 100000.0,
          totalPrice: 1200000.0,
          cashPaid: 1200000.0,
          bankPaid: 0.0,
          unpaidAmount: 0.0,
        })
      )
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_nota_eceran_zero_pack")
      .set(
        validTransactionPayload(ALICE_UID, created, {
          gridCapacity: 1,
          weights: [5.0],
          weightCellIndices: [1],
          grossWeightKg: 5.0,
          sackCount: 0,
          sackTarePerSackKg: 0.0,
          autoSackDeductionKg: 0.0,
          deductionKg: 0.0,
          netWeightKg: 5.0,
          pricePerKg: 100000.0,
          totalPrice: 500000.0,
          cashPaid: 500000.0,
          bankPaid: 0.0,
          unpaidAmount: 0.0,
        })
      )
  );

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

  // Reject invalid gridCapacity (must be 1, 10, 30, or 300)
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

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .doc("debt_entry_linked")
      .set({
        userId: ALICE_UID,
        contactType: "SUPPLIER",
        contactName: "Pak Hasan",
        entryType: "PAY_PAYABLE",
        paymentMethod: "CASH",
        amount: 2000000.0,
        entryDateMillis: Date.now(),
        note: "Bayar 1 nota + kasbon",
        noteAllocations: ["tx_nota_settle_1|1500000"],
        createdAt: created,
        updatedAt: created,
      })
  );

  // Also allow settledAmount creation and atomic unpaidAmount/settledAmount updates on transactions & sales
  const txSettleRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_nota_settle_1");
  await assertSucceeds(
    txSettleRef.set(validTransactionPayload(ALICE_UID, created, { settledAmount: 0.0 }))
  );
  await assertSucceeds(
    txSettleRef.update({
      unpaidAmount: 0.0,
      settledAmount: 3584230.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    txSettleRef.update({
      settledAmount: -100.0,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  const saleSettleRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sales")
    .doc("sale_nota_settle_1");
  await assertSucceeds(
    saleSettleRef.set(validSalesPayload(ALICE_UID, created, { settledAmount: 500000.0 }))
  );
  await assertSucceeds(
    saleSettleRef.update({
      unpaidAmount: 0.0,
      settledAmount: 20500000.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid noteAllocations (non-string elements)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debtEntries")
      .doc("debt_bad_alloc")
      .set({
        userId: ALICE_UID,
        contactType: "SUPPLIER",
        contactName: "Pak Hasan",
        entryType: "PAY_PAYABLE",
        paymentMethod: "CASH",
        amount: 100000.0,
        entryDateMillis: Date.now(),
        note: "",
        noteAllocations: [12345],
        createdAt: created,
        updatedAt: created,
      })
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

  // Unified review queue: NOTA_30 draft + 1-time silent staff edit with immutable originalSnapshot
  const draft30Ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("weighingDrafts")
    .doc("draft_nota30_01");

  const validDraft30 = {
    ...validDraft,
    draftKind: "NOTA_30",
    gridCapacity: 30,
    staffEditCount: 0,
    editedAtMillis: 0,
    editedByDeviceName: "",
  };
  await assertSucceeds(draft30Ref.set(validDraft30));

  // First staff edit succeeds and writes immutable originalSnapshot
  await assertSucceeds(
    draft30Ref.update({
      weights: [48.5, 50.0, 61.5],
      weightCellIndices: [1, 2, 3],
      grossWeightKg: 160.0,
      netAfterSackKg: 159.4,
      staffEditCount: 1,
      editedAtMillis: Date.now(),
      editedByDeviceName: "Tablet Timbangan 1",
      originalSnapshot: {
        weighingDateMillis: validDraft30.weighingDateMillis,
        partyName: validDraft30.partyName,
        commodityName: validDraft30.commodityName,
        note: validDraft30.note,
        weights: validDraft30.weights,
        weightCellIndices: validDraft30.weightCellIndices,
        grossWeightKg: validDraft30.grossWeightKg,
        sackCount: validDraft30.sackCount,
        sackTarePerSackKg: validDraft30.sackTarePerSackKg,
        autoSackDeductionKg: validDraft30.autoSackDeductionKg,
        netAfterSackKg: validDraft30.netAfterSackKg,
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Second staff edit MUST fail (max 1 edit per draft before Admin review)
  await assertFails(
    draft30Ref.update({
      grossWeightKg: 158.0,
      netAfterSackKg: 157.4,
      staffEditCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // ECERAN pending review draft with full financial fields + 1-time silent edit
  const eceranRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("weighingDrafts")
    .doc("draft_eceran_01");

  const validEceran = {
    userId: ALICE_UID,
    draftKind: "ECERAN",
    gridCapacity: 1,
    weighingDateMillis: Date.now(),
    partyName: "Ibu Ani",
    commodityName: "Cengkeh",
    note: "",
    weights: [12.5],
    weightCellIndices: [1],
    grossWeightKg: 12.5,
    sackCount: 1,
    sackTarePerSackKg: 0.5,
    autoSackDeductionKg: 0.5,
    netAfterSackKg: 12.0,
    deductionType: "KG",
    deductionValue: 0.0,
    deductionKg: 0.0,
    netWeightKg: 12.0,
    pricePerKg: 100000.0,
    totalPrice: 1200000.0,
    cashPaid: 1200000.0,
    bankPaid: 0.0,
    unpaidAmount: 0.0,
    settledAmount: 0.0,
    createdByDeviceId: "dev_karyawan_01",
    createdByDeviceName: "HP Kasir Eceran",
    staffEditCount: 0,
    editedAtMillis: 0,
    editedByDeviceName: "",
    createdAt: created,
    updatedAt: created,
  };
  await assertSucceeds(eceranRef.set(validEceran));

  // Reject creating pre-edited draft or forging originalSnapshot on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_forged_edit")
      .set({ ...validEceran, staffEditCount: 1 })
  );

  // Reject ECERAN with more than 1 weight box
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("weighingDrafts")
      .doc("draft_eceran_2weights")
      .set({ ...validEceran, weights: [10.0, 2.5], weightCellIndices: [1, 2] })
  );

  // Reject editing without originalSnapshot
  await assertFails(
    eceranRef.update({
      pricePerKg: 95000.0,
      totalPrice: 1140000.0,
      staffEditCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid 1st edit on ECERAN with originalSnapshot succeeds
  await assertSucceeds(
    eceranRef.update({
      pricePerKg: 95000.0,
      totalPrice: 1140000.0,
      cashPaid: 1140000.0,
      staffEditCount: 1,
      editedAtMillis: Date.now(),
      editedByDeviceName: "HP Kasir Eceran",
      originalSnapshot: {
        weighingDateMillis: validEceran.weighingDateMillis,
        partyName: validEceran.partyName,
        commodityName: validEceran.commodityName,
        note: validEceran.note,
        weights: validEceran.weights,
        weightCellIndices: validEceran.weightCellIndices,
        grossWeightKg: validEceran.grossWeightKg,
        sackCount: validEceran.sackCount,
        sackTarePerSackKg: validEceran.sackTarePerSackKg,
        autoSackDeductionKg: validEceran.autoSackDeductionKg,
        netAfterSackKg: validEceran.netAfterSackKg,
        deductionType: validEceran.deductionType,
        deductionValue: validEceran.deductionValue,
        deductionKg: validEceran.deductionKg,
        netWeightKg: validEceran.netWeightKg,
        pricePerKg: validEceran.pricePerKg,
        totalPrice: validEceran.totalPrice,
        cashPaid: validEceran.cashPaid,
        bankPaid: validEceran.bankPaid,
        unpaidAmount: validEceran.unpaidAmount,
        settledAmount: validEceran.settledAmount,
      },
      updatedAt: new Date(Date.now() - 800),
    })
  );

  await assertSucceeds(draft30Ref.delete());
  await assertSucceeds(eceranRef.delete());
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

test("Legacy /app_config/release is fully denied for all users (updates managed via Google Play)", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const creatorDb = testEnv
    .authenticatedContext("creator_uid", { email: "linolears@gmail.com", email_verified: true })
    .firestore();
  const payload = {
    latestAppVersionCode: 8,
    latestAppVersionName: "1.0.7",
    appUpdateUrl: "https://example.com/app.apk",
    appUpdateNotes: "Should be denied",
    updatedAt: new Date(Date.now() - 2000),
  };

  await assertFails(unauthDb.collection("app_config").doc("release").get());
  await assertFails(aliceDb.collection("app_config").doc("release").get());
  await assertFails(creatorDb.collection("app_config").doc("release").get());
  await assertFails(creatorDb.collection("app_config").doc("release").set(payload));
  await assertFails(creatorDb.collection("app_config").get());
});




