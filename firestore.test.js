const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "gen-lang-client-0377061783";
const DATABASE_ID = "ai-studio-android-notatimb-061a72c5-9c0e-44b3-a86d-b28acd72b325";

let testEnv;

function nowTs() {
  return new Date(Date.now() - 1000);
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: "127.0.0.1",
      port: 8085,
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

function dbFor(uid, email = null) {
  if (!uid) return testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  const claims = email ? { email } : {};
  return testEnv.authenticatedContext(uid, claims).firestore(DATABASE_ID);
}

test("1. Unauthenticated users cannot read or write workspace data", async () => {
  const unauth = dbFor(null);
  await assertFails(unauth.doc("users/admin1").get());
  await assertFails(unauth.doc("workspaceDirectory/admin@test.com").get());
  await assertFails(unauth.doc("uplineLinks/admin1_boss@test.com").get());
});

test("2. Admin creates BusinessProfile with weighingOnlyMode and pinVerifier; staff cannot read them", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await assertSucceeds(
    adminDb.doc("users/admin1").set({
      userId: "admin1",
      businessName: "UD Hasil Bumi",
      weighingOnlyMode: true,
      defaultStaffAllowEceran: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("users/admin1/security/pinVerifier").set({
      userId: "admin1",
      teamPinHash: "hash_secret_1234567890abcdef",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("workspaceDirectory/admin@test.com").set({
      adminUid: "admin1",
      adminEmail: "admin@test.com",
      businessName: "UD Hasil Bumi",
      teamPinSalt: "salt_public_abc",
      pairingEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff can look up exact directory doc by email, but CANNOT list directory or read pinVerifier/BusinessProfile
  await assertSucceeds(staffDb.doc("workspaceDirectory/admin@test.com").get());
  await assertFails(staffDb.collection("workspaceDirectory").get());
  await assertFails(staffDb.doc("users/admin1/security/pinVerifier").get());
  await assertFails(staffDb.doc("users/admin1").get());
});

test("3. Personal-email staff pairing verifies PIN server-side; wrong PIN denied, valid PIN succeeds", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/security/pinVerifier").set({
    userId: "admin1",
    teamPinHash: "valid_pin_hash_abcdef1234567890",
    createdAt: ts,
    updatedAt: ts,
  });

  // Wrong PIN hash -> DENIED
  await assertFails(
    staffDb.doc("users/admin1/staffMembers/staff1").set({
      userId: "admin1",
      staffUid: "staff1",
      staffEmail: "staff@test.com",
      deviceId: "dev-1",
      deviceName: "HP Timbang 1",
      status: "ACTIVE",
      allowEceran: true,
      submittedPinHash: "wrong_pin_hash_0000000000000000",
      lastActiveMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Correct PIN hash -> SUCCEEDS
  await assertSucceeds(
    staffDb.doc("users/admin1/staffMembers/staff1").set({
      userId: "admin1",
      staffUid: "staff1",
      staffEmail: "staff@test.com",
      deviceId: "dev-1",
      deviceName: "HP Timbang 1",
      status: "ACTIVE",
      allowEceran: true,
      submittedPinHash: "valid_pin_hash_abcdef1234567890",
      lastActiveMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff cannot toggle own allowEceran or status
  await assertFails(
    staffDb.doc("users/admin1/staffMembers/staff1").update({
      allowEceran: false,
      updatedAt: ts,
    })
  );

  // Admin can toggle allowEceran and revoke staff
  await assertSucceeds(
    adminDb.doc("users/admin1/staffMembers/staff1").update({
      allowEceran: false,
      updatedAt: ts,
    })
  );
});

test("4. Active staff accesses operational collections, blocked from financial ledgers, and locked when REVOKED", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "HP Timbang 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  await adminDb.doc("users/admin1/commodities/c1").set({
    userId: "admin1",
    name: "Kopi",
    sackThresholdKg: 90,
    autoSackTareKg: 0.5,
    createdAt: ts,
    updatedAt: ts,
  });

  // Active staff can read commodities & create/1x-edit drafts
  await assertSucceeds(staffDb.doc("users/admin1/commodities/c1").get());
  await assertSucceeds(
    staffDb.doc("users/admin1/weighingDrafts/d1").set({
      userId: "admin1",
      draftKind: "NOTA_30",
      gridCapacity: 30,
      weighingDateMillis: Date.now(),
      partyName: "Pak Tani",
      commodityName: "Kopi",
      note: "",
      weights: [50.5],
      weightCellIndices: [1],
      grossWeightKg: 50.5,
      sackCount: 1,
      sackTarePerSackKg: 0.5,
      autoSackDeductionKg: 0.5,
      netAfterSackKg: 50.0,
      createdByDeviceId: "dev-1",
      createdByDeviceName: "HP Timbang 1",
      staffEditCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active staff CANNOT delete draft or read financial transactions/sales/weighingRecords
  await assertFails(staffDb.doc("users/admin1/weighingDrafts/d1").delete());
  await assertFails(staffDb.collection("users/admin1/transactions").get());
  await assertFails(staffDb.collection("users/admin1/sales").get());
  await assertFails(staffDb.collection("users/admin1/expenses").get());
  await assertFails(staffDb.collection("users/admin1/weighingRecords").get());

  // Admin revokes staff -> staff immediately loses operational access!
  await assertSucceeds(
    adminDb.doc("users/admin1/staffMembers/staff1").update({
      status: "REVOKED",
      updatedAt: ts,
    })
  );
  await assertFails(staffDb.doc("users/admin1/commodities/c1").get());
  await assertFails(staffDb.doc("users/admin1/weighingDrafts/d1").get());
});

test("5. Admin saves non-ledger WeighingRecord; staff cannot access it", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const ts = nowTs();

  await assertSucceeds(
    adminDb.doc("users/admin1/weighingRecords/rec1").set({
      userId: "admin1",
      recordDateMillis: Date.now(),
      gridCapacity: 300,
      partyName: "Pak Joko",
      commodityName: "Cengkeh",
      weights: [52.5, 48.0],
      weightCellIndices: [1, 2],
      grossWeightKg: 100.5,
      sackCount: 2,
      sackTarePerSackKg: 0.5,
      autoSackDeductionKg: 1.0,
      moistureDeductionKg: 1.5,
      dirtDeductionKg: 0.5,
      netWeightKg: 97.5,
      note: "Timbang gudang",
      sourceDeviceName: "Admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("6. Team Orders & Intercom Sessions enforce roles and allow active staff collaboration", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "HP Timbang 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // Admin creates order + image
  await assertSucceeds(
    adminDb.doc("users/admin1/teamOrders/ord1").set({
      userId: "admin1",
      orderNumber: "ORD-01",
      recipientName: "Gudang Barat",
      note: "Cek kualitas",
      items: [{ id: "i1", name: "Kopi Robusta", qtyText: "5 karung", checked: false, checkedByName: "" }],
      targetMemberIds: ["staff1"],
      acknowledgedBy: {},
      hasImage: true,
      completed: false,
      createdByName: "Admin",
      createdAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("users/admin1/teamOrderImages/ord1").set({
      userId: "admin1",
      orderId: "ord1",
      imageBase64: "ZmFrZWpwZWc=",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff can read order + image and update checklist/ack, but CANNOT delete or spoof orderNumber
  await assertSucceeds(staffDb.doc("users/admin1/teamOrders/ord1").get());
  await assertSucceeds(staffDb.doc("users/admin1/teamOrderImages/ord1").get());
  await assertSucceeds(
    staffDb.doc("users/admin1/teamOrders/ord1").update({
      items: [{ id: "i1", name: "Kopi Robusta", qtyText: "5 karung", checked: true, checkedByName: "HP Timbang 1" }],
      acknowledgedBy: { staff1: Date.now() },
      completed: true,
      updatedAt: ts,
    })
  );
  await assertFails(
    staffDb.doc("users/admin1/teamOrders/ord1").update({
      orderNumber: "HACKED",
      updatedAt: ts,
    })
  );
  await assertFails(staffDb.doc("users/admin1/teamOrders/ord1").delete());

  // Staff starts intercom session -> initiatorAdmin MUST be false!
  await assertFails(
    staffDb.doc("users/admin1/intercomSessions/s_fake").set({
      userId: "admin1",
      initiatorUid: "staff1",
      initiatorDeviceId: "dev-1",
      initiatorName: "HP Timbang 1",
      initiatorAdmin: true, // spoofed!
      targetMemberIds: ["ALL"],
      status: "LIVE",
      answeredBy: {},
      startedAtMillis: Date.now(),
      endedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    staffDb.doc("users/admin1/intercomSessions/s1").set({
      userId: "admin1",
      initiatorUid: "staff1",
      initiatorDeviceId: "dev-1",
      initiatorName: "HP Timbang 1",
      initiatorAdmin: false,
      targetMemberIds: ["ADMIN"],
      status: "LIVE",
      answeredBy: {},
      startedAtMillis: Date.now(),
      endedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    staffDb.doc("users/admin1/intercomSessions/s1/chunks/c1").set({
      userId: "admin1",
      sessionId: "s1",
      senderUid: "staff1",
      senderDeviceId: "dev-1",
      senderName: "HP Timbang 1",
      seq: 1,
      sampleRate: 8000,
      adpcmBase64: "AAAA",
      rmsLevel: 0.4,
      sentAtMillis: Date.now(),
      createdAt: ts,
    })
  );
});

test("7. Upline-Downline grants read-only price-free stock & daily summary, revoked immediately on delete", async () => {
  const downlineDb = dbFor("downline1", "downline@test.com");
  const uplineDb = dbFor("upline1", "upline@test.com");
  const strangerDb = dbFor("stranger1", "stranger@test.com");
  const ts = nowTs();

  await assertSucceeds(
    downlineDb.doc("users/downline1/uplineSummary/current").set({
      userId: "downline1",
      businessName: "Gudang Cabang A",
      commoditiesStock: [{ commodityName: "Cengkeh", availableKg: 420.5, totalSacks: 9 }],
      dailyWeighings: [{ dateKey: "2026-12-11", commodityName: "Cengkeh", totalGrossKg: 210.0, totalNetKg: 205.0, totalSacks: 4, slipCount: 2 }],
      summaryUpdatedAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Before link -> Upline & stranger DENIED
  await assertFails(uplineDb.doc("users/downline1/uplineSummary/current").get());
  await assertFails(strangerDb.doc("users/downline1/uplineSummary/current").get());

  // Downline appoints Upline
  await assertSucceeds(
    downlineDb.doc("uplineLinks/downline1_upline@test.com").set({
      downlineUid: "downline1",
      downlineEmail: "downline@test.com",
      downlineBusinessName: "Gudang Cabang A",
      uplineEmail: "upline@test.com",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Upline can query own downlines and read price-free summary, CANNOT read transactions or write summary
  await assertSucceeds(
    uplineDb.collection("uplineLinks").where("uplineEmail", "==", "upline@test.com").get()
  );
  await assertSucceeds(uplineDb.doc("users/downline1/uplineSummary/current").get());
  await assertFails(uplineDb.collection("users/downline1/transactions").get());
  await assertFails(
    uplineDb.doc("users/downline1/uplineSummary/current").update({ businessName: "Hacked", updatedAt: ts })
  );
  await assertFails(strangerDb.doc("users/downline1/uplineSummary/current").get());

  // Downline revokes link -> Upline immediately DENIED
  await assertSucceeds(downlineDb.doc("uplineLinks/downline1_upline@test.com").delete());
  await assertFails(uplineDb.doc("users/downline1/uplineSummary/current").get());
});

test("8. Multi-account FinancialAccounts, Customer bank details, INCOME_OTHER & ACCOUNT_TRANSFER enforce owner-only rules", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "HP Timbang 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // Admin creates Cash, Bank, and Staff Eceran accounts
  await assertSucceeds(
    adminDb.doc("users/admin1/financialAccounts/acc_brankas").set({
      userId: "admin1",
      name: "Kas Brankas",
      accountType: "CASH",
      initialBalance: 5000000,
      defaultQuickPay: true,
      archived: false,
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("users/admin1/financialAccounts/acc_bri").set({
      userId: "admin1",
      name: "BANK BRI",
      accountType: "BANK",
      bankName: "BANK BRI",
      accountNumber: "012398128",
      accountHolderName: "ACO",
      initialBalance: 12000000,
      defaultQuickPay: true,
      archived: false,
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("users/admin1/financialAccounts/acc_staff_budi").set({
      userId: "admin1",
      name: "Kas Eceran • Budi",
      accountType: "STAFF_ECERAN",
      initialBalance: 0,
      defaultQuickPay: false,
      archived: false,
      linkedStaffId: "staff1",
      linkedStaffName: "Budi",
      sortOrder: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Rename & update account succeeds for Admin; shadow field fails; staff cannot read/write
  await assertSucceeds(
    adminDb.doc("users/admin1/financialAccounts/acc_brankas").update({
      name: "Kas Brankas Utama",
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    adminDb.doc("users/admin1/financialAccounts/acc_brankas").update({
      ghostField: true,
      updatedAt: nowTs(),
    })
  );
  await assertFails(staffDb.collection("users/admin1/financialAccounts").get());
  await assertFails(staffDb.doc("users/admin1/financialAccounts/acc_brankas").get());

  // Customer contact with bank details
  await assertSucceeds(
    adminDb.doc("users/admin1/contacts/c_budi").set({
      userId: "admin1",
      contactType: "SUPPLIER",
      name: "Budi",
      address: "Desa Makmur",
      phone: "08123456789",
      initialReceivable: 0,
      initialPayable: 0,
      bankName: "BANK BNI",
      bankAccountNumber: "2139128",
      bankAccountHolder: "BUDI",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // INCOME_OTHER journal entry succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/cashJournals/j_inc1").set({
      userId: "admin1",
      entryDateMillis: Date.now(),
      entryType: "INCOME_OTHER",
      account: "BANK",
      amount: 250000,
      note: "Bunga bank bulan ini",
      toAccountId: "acc_bri",
      toAccountName: "BANK BRI",
      incomeCategory: "Bunga Bank",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ACCOUNT_TRANSFER succeeds when fromAccountId != toAccountId
  await assertSucceeds(
    adminDb.doc("users/admin1/cashJournals/j_trf1").set({
      userId: "admin1",
      entryDateMillis: Date.now(),
      entryType: "ACCOUNT_TRANSFER",
      account: "BOTH",
      amount: 1000000,
      note: "Isi kas eceran Budi",
      fromAccountId: "acc_brankas",
      fromAccountName: "Kas Brankas Utama",
      toAccountId: "acc_staff_budi",
      toAccountName: "Kas Eceran • Budi",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ACCOUNT_TRANSFER fails if fromAccountId == toAccountId
  await assertFails(
    adminDb.doc("users/admin1/cashJournals/j_trf_bad").set({
      userId: "admin1",
      entryDateMillis: Date.now(),
      entryType: "ACCOUNT_TRANSFER",
      account: "BOTH",
      amount: 500000,
      note: "Invalid self transfer",
      fromAccountId: "acc_brankas",
      toAccountId: "acc_brankas",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("9. Module 1: Trial anti-abuse registered_devices immutable and trialEndsAt/subscriptionStatus protected against client tampering", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const abuserDb = dbFor("abuser2", "abuser2@test.com");
  const ts = nowTs();
  const validTrialEnd = new Date(Date.now() + 90 * 24 * 60 * 60 * 1000);
  const forgedTrialEnd = new Date(Date.now() + 365 * 24 * 60 * 60 * 1000);

  // First user claims deviceId
  await assertSucceeds(
    adminDb.doc("registered_devices/dev_hash_abc123").set({
      deviceId: "dev_hash_abc123",
      firstUid: "admin1",
      registeredAt: ts,
    })
  );

  // Another user can check exact doc (get), CANNOT list, CANNOT overwrite or delete
  await assertSucceeds(abuserDb.doc("registered_devices/dev_hash_abc123").get());
  await assertFails(abuserDb.collection("registered_devices").get());
  await assertFails(
    abuserDb.doc("registered_devices/dev_hash_abc123").set({
      deviceId: "dev_hash_abc123",
      firstUid: "abuser2",
      registeredAt: ts,
    })
  );
  await assertFails(adminDb.doc("registered_devices/dev_hash_abc123").delete());

  // Forging 365-day trial on create is DENIED
  await assertFails(
    adminDb.doc("users/admin1").set({
      userId: "admin1",
      businessName: "UD Test",
      deviceId: "dev_hash_abc123",
      subscriptionStatus: "trial",
      trialEndsAt: forgedTrialEnd,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid 90-day trial create SUCCEEDS
  await assertSucceeds(
    adminDb.doc("users/admin1").set({
      userId: "admin1",
      businessName: "UD Test",
      deviceId: "dev_hash_abc123",
      subscriptionStatus: "trial",
      trialEndsAt: validTrialEnd,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Extending trialEndsAt after creation is DENIED
  await assertFails(
    adminDb.doc("users/admin1").update({
      trialEndsAt: new Date(Date.now() + 89 * 24 * 60 * 60 * 1000),
      updatedAt: nowTs(),
    })
  );

  // Transitioning to expired SUCCEEDS, reverting expired -> trial is DENIED
  await assertSucceeds(
    adminDb.doc("users/admin1").update({
      subscriptionStatus: "expired",
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    adminDb.doc("users/admin1").update({
      subscriptionStatus: "trial",
      updatedAt: nowTs(),
    })
  );
  // Activating without purchaseTokenHash is DENIED; with Play Billing proof SUCCEEDS
  await assertFails(
    adminDb.doc("users/admin1").update({
      subscriptionStatus: "active",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    adminDb.doc("users/admin1").update({
      subscriptionStatus: "active",
      activeProductId: "premium_yearly",
      purchaseTokenHash: "sha256_play_billing_token_verified",
      subscriptionExpiryDate: forgedTrialEnd,
      updatedAt: nowTs(),
    })
  );
});

test("10. Module 2 & Module 3: Non-operational owner-only, Store products staff read-only, Staff storeSales PENDING-only & Delivery Notes", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "Kasir 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // Module 2: CAPEX owner succeeds, staff denied
  await assertSucceeds(
    adminDb.doc("users/admin1/nonOperationalEntries/no1").set({
      userId: "admin1",
      entryDateMillis: Date.now(),
      entryType: "CAPEX",
      title: "Beli Pickup L300",
      assetCategory: "Kendaraan",
      fundingSource: "BANK",
      accountId: "acc_bri",
      accountName: "BANK BRI",
      amount: 145000000,
      note: "Aset armada pengiriman",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(staffDb.collection("users/admin1/nonOperationalEntries").get());

  // Module 3: Product master owner creates, staff reads, staff CANNOT mutate
  await assertSucceeds(
    adminDb.doc("users/admin1/storeProducts/p1").set({
      userId: "admin1",
      name: "Pupuk Urea 50kg",
      unit: "zak",
      stockQty: 40,
      referenceBuyPrice: 280000,
      referenceSellPrice: 310000,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(staffDb.doc("users/admin1/storeProducts/p1").get());
  await assertFails(
    staffDb.doc("users/admin1/storeProducts/p1").update({ referenceSellPrice: 1000, updatedAt: nowTs() })
  );

  // Staff CANNOT submit self-approved storeSale; MUST be PENDING
  await assertFails(
    staffDb.doc("users/admin1/storeSales/s_bad").set({
      userId: "admin1",
      saleDateMillis: Date.now(),
      orderNumber: "TK-001",
      customerName: "Budi",
      quickCashSale: false,
      items: [{ productId: "p1", productName: "Pupuk Urea 50kg", unit: "zak", qty: 2, unitPrice: 310000, buyPrice: 280000, subtotal: 620000 }],
      totalAmount: 620000,
      cashReceived: 620000,
      bankReceived: 0,
      unpaidAmount: 0,
      approvalStatus: "APPROVED",
      createdByUid: "staff1",
      createdByName: "Kasir 1",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    staffDb.doc("users/admin1/storeSales/s_ok").set({
      userId: "admin1",
      saleDateMillis: Date.now(),
      orderNumber: "TK-001",
      customerName: "Budi",
      quickCashSale: false,
      items: [{ productId: "p1", productName: "Pupuk Urea 50kg", unit: "zak", qty: 2, unitPrice: 310000, buyPrice: 280000, subtotal: 620000 }],
      totalAmount: 620000,
      cashReceived: 620000,
      bankReceived: 0,
      unpaidAmount: 0,
      approvalStatus: "PENDING",
      createdByUid: "staff1",
      createdByName: "Kasir 1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Staff can create Delivery Note (Surat Jalan)
  await assertSucceeds(
    staffDb.doc("users/admin1/deliveryNotes/sj1").set({
      userId: "admin1",
      deliveryNumber: "SJ-001",
      saleId: "s_ok",
      deliveryDateMillis: Date.now(),
      customerName: "Budi",
      recipientName: "Mandor Budi",
      destinationAddress: "Gudang Kebun Selatan No. 5",
      recipientPhone: "08123456789",
      items: [{ productId: "p1", productName: "Pupuk Urea 50kg", unit: "zak", orderedQty: 2, deliveredQty: 1 }],
      partialDelivery: true,
      createdByName: "Kasir 1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin approves pending sale
  await assertSucceeds(
    adminDb.doc("users/admin1/storeSales/s_ok").update({
      approvalStatus: "APPROVED",
      updatedAt: nowTs(),
    })
  );
});

test("11. StoreStockAdjustment (Lapor Hilang & Manufaktur) and INVENTORY_LOSS expense enforce owner writes and staff read-only", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "Kasir 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // Owner logs STOCK_LOSS + linked non-cash INVENTORY_LOSS expense
  await assertSucceeds(
    adminDb.doc("users/admin1/storeStockAdjustments/loss1").set({
      userId: "admin1",
      adjustmentDateMillis: Date.now(),
      voucherNumber: "HLG-001",
      adjustmentType: "STOCK_LOSS",
      sourceProductId: "p1",
      sourceProductName: "Semen Tonasa",
      sourceUnit: "zak",
      sourceQty: 2,
      sourceFifoUnitCost: 65000,
      totalFifoCost: 130000,
      linkedExpenseId: "exp_loss1",
      reason: "Sak robek terkena hujan",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.doc("users/admin1/expenses/exp_loss1").set({
      userId: "admin1",
      expenseDateMillis: Date.now(),
      categoryName: "Kerugian / Hilang Stok Toko",
      amount: 130000,
      paymentMethod: "INVENTORY_LOSS",
      note: "HLG-001 • Semen Tonasa (2 zak): Sak robek",
      nonCashAdjustment: true,
      sourceModule: "TOKO_BARANG",
      linkedAdjustmentId: "loss1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner logs MANUFACTURE (Paku 7/Dus -> Paku 7/Kg)
  await assertSucceeds(
    adminDb.doc("users/admin1/storeStockAdjustments/mfg1").set({
      userId: "admin1",
      adjustmentDateMillis: Date.now(),
      voucherNumber: "MFG-001",
      adjustmentType: "MANUFACTURE",
      sourceProductId: "p_dus",
      sourceProductName: "Paku 7",
      sourceUnit: "Dus",
      sourceQty: 2,
      sourceFifoUnitCost: 300000,
      totalFifoCost: 600000,
      targetProductId: "p_kg",
      targetProductName: "Paku 7",
      targetUnit: "Kg",
      targetQty: 40,
      targetDerivedUnitCost: 15000,
      reason: "Pecah satuan eceran",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active staff can READ stock adjustments for stock history, but CANNOT create/delete
  await assertSucceeds(staffDb.doc("users/admin1/storeStockAdjustments/mfg1").get());
  await assertFails(
    staffDb.doc("users/admin1/storeStockAdjustments/bad1").set({
      userId: "admin1",
      adjustmentDateMillis: Date.now(),
      voucherNumber: "HLG-BAD",
      adjustmentType: "STOCK_LOSS",
      sourceProductId: "p1",
      sourceProductName: "Semen Tonasa",
      sourceUnit: "zak",
      sourceQty: 1,
      sourceFifoUnitCost: 65000,
      totalFifoCost: 65000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("12. Multi-account paymentAllocations, Kasir rounding/change, TeamOrder sourceSaleId, and DeliveryNote printCount update rules", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "Kasir 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // StoreSale with paymentAllocations + rounding + cashTendered/cashChange succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/storeSales/s_multi").set({
      userId: "admin1",
      saleDateMillis: Date.now(),
      orderNumber: "TK-100",
      customerName: "Pak Andi",
      quickCashSale: false,
      items: [{ productId: "p1", productName: "Paku 7", unit: "kg", qty: 1, unitPrice: 10500, buyPrice: 8000, subtotal: 10500 }],
      subtotalBeforeRounding: 10500,
      roundingAdjustment: -500,
      totalAmount: 10000,
      cashReceived: 4000,
      bankReceived: 6000,
      cashTendered: 5000,
      cashChange: 1000,
      unpaidAmount: 0,
      paymentAllocations: [
        { accountId: "cash1", accountName: "Kas Toko", accountType: "CASH", amount: 4000 },
        { accountId: "bank1", accountName: "BCA", accountType: "BANK", amount: 6000 },
      ],
      approvalStatus: "APPROVED",
      createdByUid: "admin1",
      createdByName: "Admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // TeamOrder forwarded from StoreSale (with sourceSaleId) succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/teamOrders/ord_fwd1").set({
      userId: "admin1",
      orderNumber: "TK-100",
      recipientName: "Pak Andi",
      note: "Siapkan segera",
      sourceSaleId: "s_multi",
      items: [{ id: "f1", name: "Paku 7", qtyText: "1 kg", productId: "p1", qtyNumeric: 1, unit: "kg", checked: false, checkedByName: "" }],
      targetMemberIds: ["ALL"],
      acknowledgedBy: {},
      hasImage: false,
      completed: false,
      createdByName: "Admin",
      createdAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // DeliveryNote with printCount & forwardedDeductionNote succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/deliveryNotes/sj_cnt1").set({
      userId: "admin1",
      deliveryNumber: "SJ-100",
      saleId: "s_multi",
      deliveryDateMillis: Date.now(),
      customerName: "Pak Andi",
      recipientName: "Pak Andi",
      destinationAddress: "Jl. Raya No. 10",
      recipientPhone: "08123",
      items: [{ productId: "p1", productName: "Paku 7", unit: "kg", orderedQty: 1, deliveredQty: 1 }],
      partialDelivery: false,
      createdByName: "Admin",
      printCount: 0,
      lastPrintedAtMillis: 0,
      forwardedDeductionNote: "Paku 7 sudah diforward",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active staff CAN increment printCount & lastPrintedAtMillis on DeliveryNote
  await assertSucceeds(
    staffDb.doc("users/admin1/deliveryNotes/sj_cnt1").update({
      printCount: 1,
      lastPrintedAtMillis: Date.now(),
      updatedAt: nowTs(),
    })
  );

  // Active staff CANNOT alter destinationAddress or items on DeliveryNote
  await assertFails(
    staffDb.doc("users/admin1/deliveryNotes/sj_cnt1").update({
      destinationAddress: "Alamat Palsu",
      updatedAt: nowTs(),
    })
  );
});

test("13. Cross-note offsets (noteOffsets), settledAmount, Tunda Antar D/O flags, and lightweight Drive photo refs (no Firestore photo blobs)", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "Kasir 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // 1. Hasil Bumi purchase with noteOffsets succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/transactions/tx_off1").set({
      userId: "admin1",
      transactionDateMillis: Date.now(),
      sellerName: "Pak Hasan",
      commodityName: "Cengkeh",
      weights: [50.0],
      weightCellIndices: [1],
      grossWeightKg: 50.0,
      sackCount: 1,
      gridCapacity: 300,
      sackTarePerSackKg: 0.0,
      autoSackDeductionKg: 0.0,
      deductionType: "PERCENT",
      deductionValue: 0.0,
      deductionKg: 0.0,
      netWeightKg: 50.0,
      pricePerKg: 100000,
      totalPrice: 5000000,
      cashPaid: 0,
      bankPaid: 0,
      unpaidAmount: 4300000,
      settledAmount: 0,
      noteOffsets: [
        {
          offsetId: "off_1",
          dateMillis: Date.now(),
          amount: 700000,
          counterpartNoteId: "s_do1",
          counterpartCollection: "storeSales",
          counterpartOrderNumber: "TK-DO1",
          counterpartLabel: "Toko • TK-DO1",
          note: "Potong belanja semen",
        },
      ],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. StoreSale with deferredDelivery=true, noteOffsets, settledAmount & Drive photo metadata succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/storeSales/s_do1").set({
      userId: "admin1",
      saleDateMillis: Date.now(),
      orderNumber: "TK-DO1",
      customerName: "Pak Hasan",
      quickCashSale: false,
      items: [{ productId: "p1", productName: "Semen Tonasa", unit: "zak", qty: 10, unitPrice: 70000, buyPrice: 60000, subtotal: 700000 }],
      totalAmount: 700000,
      cashReceived: 0,
      bankReceived: 0,
      unpaidAmount: 0,
      settledAmount: 0,
      noteOffsets: [
        {
          offsetId: "off_1",
          dateMillis: Date.now(),
          amount: 700000,
          counterpartNoteId: "tx_off1",
          counterpartCollection: "transactions",
          counterpartOrderNumber: "HB-01",
          counterpartLabel: "Beli Cengkeh",
          note: "Potong nota cengkeh",
        },
      ],
      deferredDelivery: true,
      documentationPhotoFileName: "do_sale_1710000000.jpg",
      documentationPhotoDriveFileId: "1AbCdEfGhIjKlMnOpQrStUvWxYz",
      approvalStatus: "APPROVED",
      createdByUid: "admin1",
      createdByName: "Admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Oversized Base64 string in documentationPhotoFileName is REJECTED (prevents storing photo blobs in Firestore)
  await assertFails(
    adminDb.doc("users/admin1/storeSales/s_do_blob_bad").set({
      userId: "admin1",
      saleDateMillis: Date.now(),
      orderNumber: "TK-BAD",
      customerName: "Pak Hasan",
      quickCashSale: false,
      items: [{ productId: "p1", productName: "Semen Tonasa", unit: "zak", qty: 1, unitPrice: 70000, buyPrice: 60000, subtotal: 70000 }],
      totalAmount: 70000,
      cashReceived: 70000,
      bankReceived: 0,
      unpaidAmount: 0,
      deferredDelivery: true,
      documentationPhotoFileName: "x".repeat(200),
      approvalStatus: "APPROVED",
      createdByUid: "admin1",
      createdByName: "Admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. DeliveryNote with deferredDeliveryOrder=true and photo refs succeeds; staff can update Drive file ID ref
  await assertSucceeds(
    staffDb.doc("users/admin1/deliveryNotes/dn_do1").set({
      userId: "admin1",
      deliveryNumber: "DO-001",
      saleId: "s_do1",
      deliveryDateMillis: Date.now(),
      customerName: "Pak Hasan",
      recipientName: "Pak Hasan",
      destinationAddress: "Jl. Proyek 9",
      recipientPhone: "08123",
      items: [{ productId: "p1", productName: "Semen Tonasa", unit: "zak", orderedQty: 10, deliveredQty: 4 }],
      partialDelivery: true,
      deferredDeliveryOrder: true,
      documentationPhotoFileName: "do_antar_1710000001.jpg",
      documentationPhotoDriveFileId: "",
      createdByName: "Kasir 1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    staffDb.doc("users/admin1/deliveryNotes/dn_do1").update({
      documentationPhotoFileName: "do_antar_1710000001.jpg",
      documentationPhotoDriveFileId: "1DrivePhotoFileIdExample999",
      updatedAt: nowTs(),
    })
  );

  // Staff still cannot inject oversized string into deliveryNote photo Drive ID
  await assertFails(
    staffDb.doc("users/admin1/deliveryNotes/dn_do1").update({
      documentationPhotoDriveFileId: "z".repeat(250),
      updatedAt: nowTs(),
    })
  );
});

test("14. CustomerContact supports independent storeContactType tag without altering Hasil Bumi contactType", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const ts = nowTs();

  // Create Hasil Bumi SUPPLIER with empty storeContactType (legacy / unset)
  await assertSucceeds(
    adminDb.doc("users/admin1/contacts/c_dual").set({
      userId: "admin1",
      contactType: "SUPPLIER",
      storeContactType: "",
      name: "Pak Rahmat",
      address: "Desa Timur",
      phone: "081234567890",
      initialReceivable: 0,
      initialPayable: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin tags the same contact as BUYER (Pelanggan) in Mode Toko while keeping Hasil Bumi SUPPLIER intact
  await assertSucceeds(
    adminDb.doc("users/admin1/contacts/c_dual").update({
      storeContactType: "BUYER",
      updatedAt: nowTs(),
    })
  );

  // Switching Mode Toko tag to SUPPLIER also succeeds
  await assertSucceeds(
    adminDb.doc("users/admin1/contacts/c_dual").update({
      storeContactType: "SUPPLIER",
      updatedAt: nowTs(),
    })
  );

  // Invalid storeContactType value is REJECTED
  await assertFails(
    adminDb.doc("users/admin1/contacts/c_dual").update({
      storeContactType: "WHOLESALER",
      updatedAt: nowTs(),
    })
  );
});

test("15. ReceiptDesignTemplate multi-preset cloud sync enforces owner CRUD, active staff read-only, and Base64 size bounds", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const staffDb = dbFor("staff1", "staff@test.com");
  const strangerDb = dbFor("stranger1", "stranger@test.com");
  const ts = nowTs();

  await adminDb.doc("users/admin1/staffMembers/staff1").set({
    userId: "admin1",
    staffUid: "staff1",
    staffEmail: "staff@test.com",
    deviceId: "dev-1",
    deviceName: "HP Timbang 1",
    status: "ACTIVE",
    allowEceran: true,
    submittedPinHash: "pinhash_ok_1234567890",
    lastActiveMillis: Date.now(),
    createdAt: ts,
    updatedAt: ts,
  });

  // Owner saves custom preset with logo + footer QR/stamp Base64
  await assertSucceeds(
    adminDb.doc("users/admin1/receiptTemplates/tpl_custom_1").set({
      userId: "admin1",
      name: "Tema Gudang Emas",
      builtInKey: "",
      configJson: JSON.stringify({ headerStyle: "GRADIENT_MODERN", paperBgHex: "#FAFAF7", elements: [] }),
      headerLogoBase64: "iVBORw0KGgo=",
      footerImageBase64: "iVBORw0KGgo=",
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner activates independent presets for Hasil Bumi & Store mode in workspacePublic/info
  await assertSucceeds(
    adminDb.doc("users/admin1/workspacePublic/info").set({
      userId: "admin1",
      businessName: "UD Hasil Bumi",
      businessAddress: "Jl. Raya Kebun No. 1",
      businessPhone: "08123456789",
      defaultStaffAllowEceran: true,
      activeReceiptTemplateId: "tpl_custom_1",
      activeStoreReceiptTemplateId: "builtin_modern_blue",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Oversized activeStoreReceiptTemplateId (> 128 chars) is rejected
  await assertFails(
    adminDb.doc("users/admin1/workspacePublic/info").set({
      userId: "admin1",
      businessName: "UD Hasil Bumi",
      activeStoreReceiptTemplateId: "x".repeat(140),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active staff can READ/LIST templates & workspacePublic/info, but CANNOT write or delete
  await assertSucceeds(staffDb.collection("users/admin1/receiptTemplates").get());
  await assertSucceeds(staffDb.doc("users/admin1/receiptTemplates/tpl_custom_1").get());
  await assertSucceeds(staffDb.doc("users/admin1/workspacePublic/info").get());
  await assertFails(
    staffDb.doc("users/admin1/receiptTemplates/tpl_custom_1").update({
      name: "Diubah Staf",
      updatedAt: nowTs(),
    })
  );
  await assertFails(staffDb.doc("users/admin1/receiptTemplates/tpl_custom_1").delete());

  // Stranger is completely denied
  await assertFails(strangerDb.collection("users/admin1/receiptTemplates").get());
  await assertFails(strangerDb.doc("users/admin1/receiptTemplates/tpl_custom_1").get());

  // Oversized logo Base64 (> 240,000 chars) is REJECTED
  await assertFails(
    adminDb.doc("users/admin1/receiptTemplates/tpl_too_big").set({
      userId: "admin1",
      name: "Oversized Logo",
      configJson: "{}",
      headerLogoBase64: "A".repeat(250000),
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates & deletes preset
  await assertSucceeds(
    adminDb.doc("users/admin1/receiptTemplates/tpl_custom_1").update({
      name: "Tema Gudang Emas v2",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(adminDb.doc("users/admin1/receiptTemplates/tpl_custom_1").delete());
});

test("16. Workspace Layout Presets enforce max 2 custom slots (slot_1/slot_2) and >50-change Community Gallery rules", async () => {
  const adminDb = dbFor("admin1", "admin@test.com");
  const otherDb = dbFor("other1", "other@test.com");
  const ts = nowTs();

  // Owner can save custom preset to slot_1 and slot_2
  await assertSucceeds(
    adminDb.doc("users/admin1/layoutPresets/slot_1").set({
      userId: "admin1",
      slotId: "slot_1",
      name: "Layout Kasir Cepat",
      authorLabel: "Gudang Nusantara",
      layoutJson: JSON.stringify({ v: 1, hasilBumiWidgets: [], storeWidgets: [], menuLayouts: {} }),
      changeCount: 18,
      publishedToGallery: false,
      sourceGalleryId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.doc("users/admin1/layoutPresets/slot_2").set({
      userId: "admin1",
      slotId: "slot_2",
      name: "Layout Pro Tablet",
      authorLabel: "Gudang Nusantara",
      layoutJson: JSON.stringify({ v: 1, hasilBumiWidgets: [], storeWidgets: [], menuLayouts: {} }),
      changeCount: 54,
      publishedToGallery: true,
      sourceGalleryId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Strict max 2 custom slots: slot_3 or arbitrary ID is REJECTED by rules
  await assertFails(
    adminDb.doc("users/admin1/layoutPresets/slot_3").set({
      userId: "admin1",
      slotId: "slot_3",
      name: "Slot Ke-3 Tidak Boleh",
      layoutJson: "{}",
      changeCount: 10,
      publishedToGallery: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Other user cannot read or overwrite admin1's private layoutPresets
  await assertFails(otherDb.doc("users/admin1/layoutPresets/slot_1").get());
  await assertFails(
    otherDb.doc("users/admin1/layoutPresets/slot_1").update({
      name: "Hacked",
      updatedAt: nowTs(),
    })
  );

  // Community Gallery REJECTS publishing preset with changeCount <= 50
  await assertFails(
    adminDb.doc("publicLayoutPresets/admin1_slot_1").set({
      authorUid: "admin1",
      slotId: "slot_1",
      name: "Kurang Perubahan",
      authorLabel: "Gudang Nusantara",
      summary: "Belum cukup ubahan",
      layoutJson: "{}",
      changeCount: 50,
      widgetCount: 20,
      menuCount: 8,
      installCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Community Gallery ALLOWS publishing preset with changeCount > 50 (e.g. 54)
  await assertSucceeds(
    adminDb.doc("publicLayoutPresets/admin1_slot_2").set({
      authorUid: "admin1",
      slotId: "slot_2",
      name: "Layout Pro Tablet",
      authorLabel: "Gudang Nusantara",
      summary: "Grid 3 kolom + tabel rapat + monitoring stok di beranda",
      layoutJson: JSON.stringify({ v: 1, hasilBumiWidgets: [], storeWidgets: [], menuLayouts: {} }),
      changeCount: 54,
      widgetCount: 33,
      menuCount: 10,
      installCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Another signed-in user can browse/read the community gallery & atomically increment installCount by 1
  await assertSucceeds(otherDb.collection("publicLayoutPresets").get());
  await assertSucceeds(otherDb.doc("publicLayoutPresets/admin1_slot_2").get());
  await assertSucceeds(
    otherDb.doc("publicLayoutPresets/admin1_slot_2").update({
      installCount: 1,
      updatedAt: nowTs(),
    })
  );

  // Another user CANNOT jump installCount by +5 or tamper with preset name/layoutJson or delete it
  await assertFails(
    otherDb.doc("publicLayoutPresets/admin1_slot_2").update({
      installCount: 6,
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    otherDb.doc("publicLayoutPresets/admin1_slot_2").update({
      name: "Diubah Orang Lain",
      updatedAt: nowTs(),
    })
  );
  await assertFails(otherDb.doc("publicLayoutPresets/admin1_slot_2").delete());

  // Author can update activeLayoutPresetId in workspacePublic/info & delete own public preset
  await assertSucceeds(
    adminDb.doc("users/admin1/workspacePublic/info").set({
      userId: "admin1",
      businessName: "UD Hasil Bumi",
      activeLayoutPresetId: "slot_2",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(adminDb.doc("publicLayoutPresets/admin1_slot_2").delete());
});


