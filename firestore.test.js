const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_uid_100";
const OTHER_OWNER_UID = "owner_uid_999";
const RENTER_UID = "renter_uid_200";
const OTHER_RENTER_UID = "renter_uid_888";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRenterPayload(overrides = {}) {
  return {
    id: 1,
    fullName: "Rohit Verma",
    mobileNumber: "9876543210",
    emergencyContact: null,
    photoUri: "avatar_1",
    meterPhotoUri: null,
    roomId: 10,
    roomNumber: "101",
    monthlyRent: 6000,
    moveInDate: "01 Nov 2026",
    totalSecurityAgreed: 6000,
    securityPaid: 6000,
    securityPaidDate: "01 Nov 2026",
    securityPromiseDate: null,
    initialElectricityMeter: 100,
    electricityUnitRate: 8,
    fixedWaterCharge: 100,
    rentCycleType: "MONTH_1ST",
    isUtilitiesEnabled: true,
    tenantCategory: "FAMILY",
    familyAadharNumber: null,
    familyAadharPhotoUri: null,
    familyAadharBackPhotoUri: null,
    villageStreet: "Main Road",
    postOffice: "Sadar",
    policeStation: "Kotwali",
    district: "Varanasi",
    stateName: "Uttar Pradesh",
    pincode: "221001",
    roommatesInfo: null,
    totalFamilyMembers: 2,
    currentDueBalance: 6500,
    status: "ACTIVE",
    linkedRenterUid: RENTER_UID,
    linkedRenterEmail: "rohit@gmail.com",
    linkStatus: "ACTIVE",
    plannedLeaveDate: null,
    ...overrides,
  };
}

function validBillPayload(overrides = {}) {
  return {
    id: 77,
    renterId: 1,
    renterName: "Rohit Verma",
    roomNumber: "101",
    billMonthYear: "November 2026",
    rentAmount: 6000,
    previousElectricityMeter: 100,
    currentElectricityMeter: 150,
    electricityUnits: 50,
    electricityCost: 400,
    waterCharge: 100,
    otherCharge: 0,
    otherNote: "",
    totalBillAmount: 6500,
    paidAmount: 0,
    status: "UNPAID",
    createdDate: 1700000000000,
    dueDate: "05 Dec 2026",
    billingPeriod: "01 Nov 2026 - 30 Nov 2026",
    previousDueAmount: 0,
    advanceAdjusted: 0,
    billType: "COMBINED",
    generatedBy: "OWNER",
    submissionId: null,
    ...overrides,
  };
}

function validPaymentPayload(overrides = {}) {
  return {
    id: 500123,
    renterId: 1,
    renterUid: RENTER_UID,
    renterName: "Rohit Verma",
    roomNumber: "101",
    amountPaid: 6500,
    paymentMode: "UPI",
    paymentDate: 1700100000000,
    paymentDateFormatted: "15 Nov 2026, 10:30 AM",
    billId: 77,
    remarks: "Paid via Renter App (November 2026)",
    transactionRef: "UTR4321987654",
    paidBy: "RENTER_APP",
    billMonthYear: "November 2026",
    billingPeriod: "01 Nov 2026 - 30 Nov 2026",
    ...overrides,
  };
}

async function seedLinkedProperty({ dueBalance = 6500, billPaid = 0, billStatus = "UNPAID" } = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER_UID).set({
      role: "OWNER",
      ownerName: "Ankush Kumar",
      propertyCode: "4829-XKMP",
      upiId: "ankush@okicici",
      ownerPhone: "9999988888",
      lastUpdated: 1700000000000,
    });
    await db.collection("property_codes").doc("4829XKMP").set({
      ownerUid: OWNER_UID,
      propertyCode: "4829-XKMP",
      active: true,
      ownerName: "Ankush Kumar",
      upiId: "ankush@okicici",
      ownerPhone: "9999988888",
      updatedAt: 1700000000000,
    });
    await db.collection("renter_links").doc(RENTER_UID).set({
      renterUid: RENTER_UID,
      renterEmail: "rohit@gmail.com",
      renterName: "Rohit Verma",
      ownerUid: OWNER_UID,
      ownerName: "Ankush Kumar",
      renterId: 1,
      roomNumber: "101",
      status: "ACTIVE",
      linkedAt: 1700000000000,
      updatedAt: 1700000000000,
    });
    await db.collection("users").doc(OWNER_UID).collection("renters").doc("1").set(
      validRenterPayload({ currentDueBalance: dueBalance })
    );
    await db.collection("users").doc(OWNER_UID).collection("bills").doc("77").set(
      validBillPayload({ paidAmount: billPaid, status: billStatus })
    );
  });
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

// ==================== 1. UNAUTHENTICATED DENIALS ====================

test("Unauthenticated users are denied across all collections", async () => {
  await seedLinkedProperty();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("property_codes").doc("4829XKMP").get());
  await assertFails(unauthDb.collection("renter_links").doc(RENTER_UID).get());
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).get());
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).collection("renters").doc("1").get());
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).collection("bills").doc("77").get());
  await assertFails(unauthDb.collection("users").doc(OWNER_UID).collection("rooms").get());
  await assertFails(
    unauthDb.collection("users").doc(OWNER_UID).collection("payments").doc("1").set(validPaymentPayload())
  );
});

// ==================== 2. OWNER & CROSS-USER ISOLATION ====================

test("Owner can CRUD their own rooms, renters, bills, payments, expenses, past_renters", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ownerDoc = ownerDb.collection("users").doc(OWNER_UID);

  await assertSucceeds(
    ownerDoc.set({
      role: "OWNER",
      language: "EN",
      ownerName: "Ankush Kumar",
      registeredAt: 1700000000000,
      lastUpdated: 1700000000000,
    })
  );

  await assertSucceeds(
    ownerDoc.collection("rooms").doc("10").set({
      id: 10,
      roomNumber: "101",
      floor: "Ground Floor",
      defaultMonthlyRent: 6000,
      defaultWaterBill: 100,
      electricityUnitRate: 8,
      isOccupied: true,
    })
  );

  await assertSucceeds(ownerDoc.collection("renters").doc("1").set(validRenterPayload()));
  await assertSucceeds(ownerDoc.collection("bills").doc("77").set(validBillPayload()));
  await assertSucceeds(
    ownerDoc.collection("payments").doc("500123").set(validPaymentPayload({ paidBy: "OWNER" }))
  );
  await assertSucceeds(
    ownerDoc.collection("expenses").doc("5").set({
      id: 5,
      amount: 1200,
      category: "Repairs",
      notes: "Tap replacement",
      dateMs: 1700000000000,
      dateFormatted: "14 Nov 2026",
    })
  );
  await assertSucceeds(
    ownerDoc.collection("past_renters").doc("2").set({
      id: 2,
      roomNumber: "102",
      name: "Suresh",
      mobileNumber: "9111111111",
      aadharNumber: "123412341234",
      address: "Lucknow",
      startDate: "01 Jan 2025",
      endDate: "31 Dec 2025",
      endedDateMs: 1700000000000,
      totalRentIncludingElectricity: 60000,
    })
  );
});

test("Cross-user isolation: unrelated user cannot read or write another owner's data", async () => {
  await seedLinkedProperty();
  const otherDb = testEnv.authenticatedContext(OTHER_OWNER_UID).firestore();
  const targetOwnerDoc = otherDb.collection("users").doc(OWNER_UID);

  await assertFails(otherDb.collection("users").get());
  await assertFails(targetOwnerDoc.get());
  await assertFails(targetOwnerDoc.collection("renters").doc("1").get());
  await assertFails(targetOwnerDoc.collection("bills").where("renterId", "==", 1).get());
  await assertFails(targetOwnerDoc.collection("payments").where("renterId", "==", 1).get());
  await assertFails(targetOwnerDoc.collection("rooms").get());
  await assertFails(targetOwnerDoc.collection("expenses").get());
  await assertFails(targetOwnerDoc.collection("past_renters").get());
  await assertFails(
    targetOwnerDoc.collection("bills").doc("99").set(validBillPayload({ id: 99 }))
  );
  await assertFails(
    otherDb.collection("renter_links").doc(RENTER_UID).get()
  );
});

// ==================== 3. PROPERTY CODES & JOIN REQUESTS ====================

test("Property codes lookup, claim, and release work as expected while blocking hijacking", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherOwnerDb = testEnv.authenticatedContext(OTHER_OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();

  await assertSucceeds(
    ownerDb.collection("property_codes").doc("4829XKMP").set({
      ownerUid: OWNER_UID,
      propertyCode: "4829-XKMP",
      active: true,
      ownerName: "Ankush Kumar",
      upiId: "ankush@okicici",
      ownerPhone: "9999988888",
      updatedAt: 1700000000000,
    })
  );

  // Exact lookup by renter succeeds; listing property_codes fails for non-owner
  await assertSucceeds(renterDb.collection("property_codes").doc("4829XKMP").get());
  await assertFails(renterDb.collection("property_codes").get());
  await assertFails(
    otherOwnerDb.collection("property_codes").where("ownerUid", "==", OWNER_UID).get()
  );

  // Another owner cannot hijack active code
  await assertFails(
    otherOwnerDb.collection("property_codes").doc("4829XKMP").set({
      ownerUid: OTHER_OWNER_UID,
      propertyCode: "4829-XKMP",
      active: true,
      updatedAt: 1700000005000,
    })
  );

  // Owner releases code
  await assertSucceeds(
    ownerDb.collection("property_codes").doc("4829XKMP").set(
      {
        ownerUid: "",
        releasedByUid: OWNER_UID,
        propertyCode: "4829-XKMP",
        active: false,
        deactivatedAt: 1700000010000,
      },
      { merge: true }
    )
  );
});

test("Join request submission, owner approval, and renter cancel/delete work with strict isolation", async () => {
  await seedLinkedProperty();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();

  const reqPayload = {
    requestId: "req_renter_1700",
    ownerUid: OWNER_UID,
    propertyCode: "4829-XKMP",
    renterUid: RENTER_UID,
    renterName: "Rohit Verma",
    renterEmail: "rohit@gmail.com",
    renterPhone: "9876543210",
    requestedRoom: "101",
    status: "PENDING",
    rejectionReason: "",
    createdAt: 1700000000000,
    emergencyContact: "9111111111",
    photoUri: null,
    tenantCategory: "FAMILY",
    totalFamilyMembers: 2,
    roommatesInfo: null,
    familyAadharNumber: "123456789012",
    familyAadharPhotoUri: null,
    familyAadharBackPhotoUri: null,
    villageStreet: "Main",
    postOffice: "PO",
    policeStation: "PS",
    district: "Varanasi",
    stateName: "UP",
    pincode: "221001",
    moveInDate: "01 Nov 2026",
    rentCycleType: "MONTH_1ST",
    totalSecurityAgreed: 6000,
    securityPaid: 6000,
    securityPaidDate: "01 Nov 2026",
    securityPromiseDate: null,
    initialElectricityMeter: 100,
    meterPhotoUri: null,
  };

  // Renter cannot forge APPROVED status or spoof another renterUid
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_fake").set({
      ...reqPayload,
      requestId: "req_fake",
      status: "APPROVED",
    })
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_spoof").set({
      ...reqPayload,
      requestId: "req_spoof",
    })
  );

  // Valid renter join request create + get
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").set(reqPayload)
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").get()
  );

  // Other renter cannot read or delete RENTER_UID's join request
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").delete()
  );

  // Owner queries pending join requests and approves
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("join_requests").where("status", "==", "PENDING").get()
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").update({
      status: "APPROVED",
      linkedRenterId: 1,
      assignedRoom: "101",
      reviewedAt: 1700000500000,
    })
  );

  // Renter can delete their own request on cancel/account delete
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("join_requests").doc("req_renter_1700").delete()
  );
});

// ==================== 4. RENTER PORTAL READS, KYC, METER SUBMISSIONS & UNLINK ====================

test("Linked renter scoped reads, KYC update, meter submissions, and unlink succeed; tampering fails", async () => {
  await seedLinkedProperty();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();

  // Scoped reads mirroring FirestoreSyncRepository queries
  await assertSucceeds(renterDb.collection("renter_links").doc(RENTER_UID).get());
  await assertSucceeds(renterDb.collection("users").doc(OWNER_UID).get());
  await assertSucceeds(renterDb.collection("users").doc(OWNER_UID).collection("renters").doc("1").get());
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("bills").where("renterId", "==", 1).get()
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("payments").where("renterId", "==", 1).get()
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("meter_submissions").where("renterUid", "==", RENTER_UID).get()
  );

  // Unfiltered or other-renter queries fail
  await assertFails(renterDb.collection("users").doc(OWNER_UID).collection("bills").get());
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("bills").where("renterId", "==", 2).get()
  );
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("payments").where("renterId", "==", 2).get()
  );
  await assertFails(renterDb.collection("users").doc(OWNER_UID).collection("renters").get());

  // Direct KYC update succeeds
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("renters").doc("1").update({
      fullName: "Rohit Kumar Verma",
      mobileNumber: "9876543211",
      emergencyContact: null,
      photoUri: "avatar_2",
      tenantCategory: "FAMILY",
      familyAadharNumber: "123412341234",
      familyAadharPhotoUri: null,
      familyAadharBackPhotoUri: null,
      villageStreet: "New Street",
      postOffice: "Sadar",
      policeStation: "Kotwali",
      district: "Varanasi",
      stateName: "Uttar Pradesh",
      pincode: "221002",
      totalFamilyMembers: 3,
      roommatesInfo: null,
      kycUpdatedAt: 1700001000000,
    })
  );

  // Renter cannot tamper with monthlyRent or roomNumber during KYC update
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("renters").doc("1").update({
      monthlyRent: 1,
    })
  );

  // Meter submission create (renter) + claim/approve (owner)
  const subRef = renterDb.collection("users").doc(OWNER_UID).collection("meter_submissions").doc("sub_1");
  await assertSucceeds(
    subRef.set({
      submissionId: "sub_1",
      ownerUid: OWNER_UID,
      renterUid: RENTER_UID,
      renterId: 1,
      renterName: "Rohit Verma",
      roomNumber: "101",
      billMonthYear: "December 2026",
      previousReading: 150,
      currentReading: 200,
      unitRate: 8,
      fixedWaterCharge: 100,
      monthlyRent: 6000,
      calculatedElectricityCost: 400,
      estimatedTotal: 6500,
      billType: "COMBINED",
      billingPeriod: "01 Dec 2026 - 31 Dec 2026",
      note: "Dec meter",
      status: "PENDING",
      rejectionReason: "",
      createdAt: 1700002000000,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("meter_submissions").doc("sub_1").update({
      status: "PROCESSING",
      processingStartedAt: 1700002005000,
    })
  );

  // Unlink flow matches unlinkRenterProperty
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("renters").doc("1").set(
      { linkStatus: "UNLINKED", linkedRenterUid: null },
      { merge: true }
    )
  );
  await assertSucceeds(renterDb.collection("renter_links").doc(RENTER_UID).delete());
});

// ==================== 5. SECTION 1 REGRESSION TESTS: RENTER SELF-PAY BOUNDS ====================

test("Linked renter valid atomic WriteBatch self-payment (full PAID and partial PARTIAL) succeeds", async () => {
  await seedLinkedProperty({ dueBalance: 6500, billPaid: 0, billStatus: "UNPAID" });
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const ownerRef = renterDb.collection("users").doc(OWNER_UID);

  // Partial payment (2500 out of 6500)
  const partialBatch = renterDb.batch();
  partialBatch.update(ownerRef.collection("bills").doc("77"), {
    paidAmount: 2500,
    status: "PARTIAL",
  });
  partialBatch.update(ownerRef.collection("renters").doc("1"), {
    currentDueBalance: 4000,
  });
  partialBatch.set(
    ownerRef.collection("payments").doc("500001"),
    validPaymentPayload({ id: 500001, amountPaid: 2500 })
  );
  await assertSucceeds(partialBatch.commit());

  // Remaining full payment (4000 -> total paid 6500, bill PAID, due 0)
  const fullBatch = renterDb.batch();
  fullBatch.update(ownerRef.collection("bills").doc("77"), {
    paidAmount: 6500,
    status: "PAID",
  });
  fullBatch.update(ownerRef.collection("renters").doc("1"), {
    currentDueBalance: 0,
  });
  fullBatch.set(
    ownerRef.collection("payments").doc("500002"),
    validPaymentPayload({ id: 500002, amountPaid: 4000 })
  );
  await assertSucceeds(fullBatch.commit());
});

test("Malicious renter self-payment payloads are blocked by security rules", async () => {
  await seedLinkedProperty({ dueBalance: 6500, billPaid: 0, billStatus: "UNPAID" });
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const ownerRef = renterDb.collection("users").doc(OWNER_UID);

  // 1. Negative currentDueBalance (advance credit fabrication) MUST FAIL
  await assertFails(
    ownerRef.collection("renters").doc("1").update({ currentDueBalance: -1000 })
  );

  // 2. Increasing due balance MUST FAIL
  await assertFails(
    ownerRef.collection("renters").doc("1").update({ currentDueBalance: 7000 })
  );

  // 3. Reducing due balance by more than 500000 in one write MUST FAIL
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OWNER_UID).collection("renters").doc("2").set(
      validRenterPayload({ id: 2, currentDueBalance: 700000, linkedRenterUid: OTHER_RENTER_UID })
    );
    await ctx.firestore().collection("renter_links").doc(OTHER_RENTER_UID).set({
      renterUid: OTHER_RENTER_UID,
      ownerUid: OWNER_UID,
      renterId: 2,
      status: "ACTIVE",
    });
  });
  const bigRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();
  await assertFails(
    bigRenterDb.collection("users").doc(OWNER_UID).collection("renters").doc("2").update({
      currentDueBalance: 100000, // reduction of 600000 > 500000
    })
  );

  // 4. Marking bill PAID when paidAmount < totalBillAmount MUST FAIL
  await assertFails(
    ownerRef.collection("bills").doc("77").update({
      paidAmount: 100,
      status: "PAID",
    })
  );

  // 5. Setting bill paidAmount > totalBillAmount MUST FAIL
  await assertFails(
    ownerRef.collection("bills").doc("77").update({
      paidAmount: 7000,
      status: "PAID",
    })
  );

  // 6. Altering totalBillAmount on a bill MUST FAIL
  await assertFails(
    ownerRef.collection("bills").doc("77").update({
      totalBillAmount: 100,
      paidAmount: 100,
      status: "PAID",
    })
  );

  // 7. Modifying an already PAID bill MUST FAIL
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OWNER_UID).collection("bills").doc("78").set(
      validBillPayload({ id: 78, paidAmount: 6500, status: "PAID" })
    );
  });
  await assertFails(
    ownerRef.collection("bills").doc("78").update({
      paidAmount: 6500,
      status: "PARTIAL",
    })
  );

  // 8. Payment amount <= 0 or > 500000 MUST FAIL
  await assertFails(
    ownerRef.collection("payments").doc("900001").set(
      validPaymentPayload({ id: 900001, amountPaid: 0 })
    )
  );
  await assertFails(
    ownerRef.collection("payments").doc("900002").set(
      validPaymentPayload({ id: 900002, amountPaid: 500001 })
    )
  );

  // 9. Spoofing paidBy == 'OWNER', invalid paymentMode, or mismatched renterUid MUST FAIL
  await assertFails(
    ownerRef.collection("payments").doc("900003").set(
      validPaymentPayload({ id: 900003, paidBy: "OWNER" })
    )
  );
  await assertFails(
    ownerRef.collection("payments").doc("900004").set(
      validPaymentPayload({ id: 900004, paymentMode: "CRYPTO" })
    )
  );
  await assertFails(
    ownerRef.collection("payments").doc("900005").set(
      validPaymentPayload({ id: 900005, renterUid: OTHER_RENTER_UID })
    )
  );

  // 10. Changing currentDueBalance when currentDueBalance <= 0 MUST FAIL
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OWNER_UID).collection("renters").doc("1").update({
      currentDueBalance: 0,
    });
  });
  await assertFails(
    ownerRef.collection("renters").doc("1").update({ currentDueBalance: -100 })
  );
  await assertFails(
    ownerRef.collection("renters").doc("1").update({ currentDueBalance: 50 })
  );
});
