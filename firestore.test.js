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

// ==================== 6. PUBLIC VACANT ROOM DISCOVERY (PHASE 2) ====================

test("Public property listings enforce owner-only writes, signed-in renter reads, and strict schema validation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherOwnerDb = testEnv.authenticatedContext(OTHER_OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const validListing = {
    ownerUid: OWNER_UID,
    propertyTitle: "Shanti Niwas",
    ownerName: "Ankush Kumar",
    contactPhone: "9999988888",
    allowPublicContact: true,
    latitude: 25.5941,
    longitude: 85.1376,
    geohash: "tunp52v4u",
    addressLine: "House 42, Boring Road",
    landmark: "Near Boring Road Crossing",
    city: "Patna",
    cityLower: "patna",
    pincode: "800001",
    vacantRoomsCount: 2,
    totalRoomsCount: 6,
    minRent: 5000,
    maxRent: 6500,
    electricityUnitRate: 9,
    vacantRoomsSummary: "102|1st Floor|5000|100|9.0\n201|2nd Floor|6500|100|9.0",
    isPubliclyListed: true,
    updatedAt: 1700003000000,
  };

  // Owner can publish their own listing and save listing preferences on profile
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set(
      {
        propertyTitle: "Shanti Niwas",
        propertyContactPhone: "9999988888",
        isPubliclyListed: true,
        allowPublicContact: true,
        propertyLatitude: 25.5941,
        propertyLongitude: 85.1376,
        propertyGeohash: "tunp52v4u",
        propertyCity: "Patna",
        propertyPincode: "800001",
        locationUpdatedAt: 1700003000000,
      },
      { merge: true }
    )
  );
  await assertSucceeds(ownerDb.collection("public_properties").doc(OWNER_UID).set(validListing));

  // Signed-in renter can read & query by geohash, pincode, and cityLower
  await assertSucceeds(renterDb.collection("public_properties").doc(OWNER_UID).get());
  await assertSucceeds(
    renterDb.collection("public_properties").orderBy("geohash").startAt("tunp5").endAt("tunp5\uf8ff").get()
  );
  await assertSucceeds(
    renterDb.collection("public_properties").where("pincode", "==", "800001").get()
  );
  await assertSucceeds(
    renterDb.collection("public_properties").where("cityLower", "==", "patna").get()
  );

  // Unauthenticated reads/writes MUST FAIL
  await assertFails(unauthDb.collection("public_properties").doc(OWNER_UID).get());
  await assertFails(unauthDb.collection("public_properties").get());

  // Other users cannot spoof, overwrite, or delete OWNER_UID's listing
  await assertFails(
    otherOwnerDb.collection("public_properties").doc(OWNER_UID).set({
      ...validListing,
      ownerUid: OTHER_OWNER_UID,
    })
  );
  await assertFails(otherOwnerDb.collection("public_properties").doc(OWNER_UID).delete());
  await assertFails(renterDb.collection("public_properties").doc(OWNER_UID).delete());

  // Forbidden sensitive fields (propertyCode, upiId) or invalid coordinates MUST FAIL
  await assertFails(
    ownerDb.collection("public_properties").doc(OWNER_UID).set({
      ...validListing,
      propertyCode: "4829-XKMP",
    })
  );
  await assertFails(
    ownerDb.collection("public_properties").doc(OWNER_UID).set({
      ...validListing,
      latitude: 120.0,
    })
  );
  await assertFails(
    ownerDb.collection("public_properties").doc(OWNER_UID).set({
      ...validListing,
      vacantRoomsCount: -1,
    })
  );

  // Owner can unpublish (delete) their own listing when toggled OFF or house is full
  await assertSucceeds(ownerDb.collection("public_properties").doc(OWNER_UID).delete());
});

// ==================== 7. RENT AGREEMENTS, TENANT ISSUES & OWNER NOTICES ====================

test("Rent Agreements enforce owner CRUD, linked renter read + acknowledge-only update, and cross-tenant isolation", async () => {
  await seedLinkedProperty();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const otherRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();

  // Link OTHER_RENTER_UID as renterId 2 under same owner
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("renter_links").doc(OTHER_RENTER_UID).set({
      renterUid: OTHER_RENTER_UID,
      ownerUid: OWNER_UID,
      renterId: 2,
      status: "ACTIVE",
    });
  });

  const agreementPayload = {
    renterId: 1,
    ownerUid: OWNER_UID,
    renterName: "Rohit Verma",
    roomNumber: "101",
    fileName: "Agreement_Room101.pdf",
    mimeType: "application/pdf",
    pageCount: 2,
    fileSizeBytes: 120000,
    pdfBase64: "JVBERi0xLjQ=",
    driveFileId: "drive_file_abc123",
    driveWebViewLink: "https://drive.google.com/file/d/drive_file_abc123/view",
    startDate: "01 Nov 2026",
    endDate: "01 Oct 2027",
    endDateMs: 1822348800000,
    noticePeriod: "1 Month",
    notes: "Standard 11-month agreement",
    uploadedAt: 1700005000000,
    updatedAt: 1700005000000,
    renterAcknowledged: false,
    acknowledgedAt: 0,
  };

  // Owner uploads agreement for renter 1
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").set(agreementPayload)
  );

  // Renter 1 can read own agreement and digitally acknowledge it
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").get()
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").update({
      renterAcknowledged: true,
      acknowledgedAt: 1700006000000,
    })
  );

  // Renter 1 CANNOT tamper with pdfBase64/endDate/notes or delete agreement
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").update({
      endDate: "01 Jan 2099",
    })
  );
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").delete()
  );

  // Renter 2 (same owner, different renterId) CANNOT read or list Renter 1's agreement
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("agreements").get()
  );

  // Owner can delete agreement
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("agreements").doc("1").delete()
  );
});

test("Tenant Issues allow linked renter raise/read/cancel-open and owner status/reply updates while blocking cross-tenant access", async () => {
  await seedLinkedProperty();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const otherRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();

  const issuePayload = {
    issueId: "iss_1_1700010000000",
    ownerUid: OWNER_UID,
    renterUid: RENTER_UID,
    renterId: 1,
    renterName: "Rohit Verma",
    roomNumber: "101",
    category: "PLUMBING",
    urgency: "URGENT",
    title: "Bathroom tap leaking",
    description: "Water leaking continuously since morning.",
    photoBase64: "",
    status: "OPEN",
    ownerReply: "",
    createdAt: 1700010000000,
    updatedAt: 1700010000000,
    resolvedAt: null,
  };

  // Renter cannot forge RESOLVED status on create
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("issues").doc("iss_fake").set({
      ...issuePayload,
      issueId: "iss_fake",
      status: "RESOLVED",
    })
  );

  // Renter raises valid OPEN issue
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).set(issuePayload)
  );

  // Renter queries own issues; other renter cannot read it
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("issues").where("renterUid", "==", RENTER_UID).get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).get()
  );

  // Owner updates status to IN_PROGRESS and adds reply
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).update({
      status: "IN_PROGRESS",
      ownerReply: "Plumber coming at 5 PM today",
      updatedAt: 1700012000000,
      resolvedAt: null,
    })
  );

  // Once IN_PROGRESS, renter cannot delete the issue
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).delete()
  );

  // Owner marks RESOLVED
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).update({
      status: "RESOLVED",
      ownerReply: "Tap replaced!",
      updatedAt: 1700015000000,
      resolvedAt: 1700015000000,
    })
  );

  // Owner can delete resolved issue
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("issues").doc(issuePayload.issueId).delete()
  );
});

test("Owner Notice Board enforces broadcast (ALL) + strictly isolated PERSONAL notices", async () => {
  await seedLinkedProperty();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const otherRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();

  // Link OTHER_RENTER_UID as renterId 2 under same owner
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("renter_links").doc(OTHER_RENTER_UID).set({
      renterUid: OTHER_RENTER_UID,
      ownerUid: OWNER_UID,
      renterId: 2,
      status: "ACTIVE",
    });
  });

  const allNotice = {
    noticeId: "ntc_all_1",
    ownerUid: OWNER_UID,
    ownerName: "Ankush Kumar",
    title: "Water tank cleaning",
    message: "Water supply paused 10 AM - 12 PM tomorrow.",
    priority: "IMPORTANT",
    targetType: "ALL",
    targetRenterId: null,
    targetRenterName: "",
    targetRoomNumber: "",
    createdAt: 1700020000000,
  };

  const personalNoticeForRenter1 = {
    noticeId: "ntc_p1_2",
    ownerUid: OWNER_UID,
    ownerName: "Ankush Kumar",
    title: "Room 101 Parking Reminder",
    message: "Please park bike near gate B.",
    priority: "GENERAL",
    targetType: "PERSONAL",
    targetRenterId: 1,
    targetRenterName: "Rohit Verma",
    targetRoomNumber: "101",
    createdAt: 1700021000000,
  };

  // Owner publishes both notices
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("notices").doc("ntc_all_1").set(allNotice)
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("notices").doc("ntc_p1_2").set(personalNoticeForRenter1)
  );

  // Renter CANNOT publish or delete notices
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("notices").doc("ntc_fake").set({
      ...allNotice,
      noticeId: "ntc_fake",
    })
  );
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("notices").doc("ntc_all_1").delete()
  );

  // Renter 1 can read ALL query and own PERSONAL query
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("notices").where("targetType", "==", "ALL").get()
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("notices").where("targetRenterId", "==", 1).get()
  );

  // Renter 2 can read ALL query, but CANNOT read Renter 1's PERSONAL notice!
  await assertSucceeds(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("notices").where("targetType", "==", "ALL").get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("notices").doc("ntc_p1_2").get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("notices").where("targetRenterId", "==", 1).get()
  );
});

// ==================== 8. VACATE REQUESTS & ROOM REASSIGNMENT LINK SYNC ====================

test("Renter Vacate Requests allow active renter create/cancel, owner approve/decline, and block cross-tenant access", async () => {
  await seedLinkedProperty();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const renterDb = testEnv.authenticatedContext(RENTER_UID).firestore();
  const otherRenterDb = testEnv.authenticatedContext(OTHER_RENTER_UID).firestore();

  const vacatePayload = {
    requestId: "vac_1_1700030000",
    ownerUid: OWNER_UID,
    renterUid: RENTER_UID,
    renterId: 1,
    renterName: "Rohit Verma",
    roomNumber: "101",
    requestedMoveOutDate: "30 Nov 2026",
    reason: "Relocating for new job",
    pendingDueSnapshot: 0,
    securityPaidSnapshot: 6000,
    status: "PENDING",
    ownerNote: "",
    createdAt: 1700030000000,
    reviewedAt: null,
  };

  // Renter cannot forge APPROVED status
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc("vac_fake").set({
      ...vacatePayload,
      requestId: "vac_fake",
      status: "APPROVED",
    })
  );

  // Active renter creates PENDING vacate request
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacatePayload.requestId).set(vacatePayload)
  );

  // Scoped reads succeed for owner and creator renter; denied for other renter
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("vacate_requests").get()
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").where("renterUid", "==", RENTER_UID).get()
  );
  await assertFails(
    otherRenterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacatePayload.requestId).get()
  );

  // Renter cannot approve their own vacate request
  await assertFails(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacatePayload.requestId).update({
      status: "APPROVED",
      reviewedAt: 1700031000000,
    })
  );

  // Owner declines with note
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacatePayload.requestId).update({
      status: "DECLINED",
      ownerNote: "Please clear electricity bill before vacating",
      reviewedAt: 1700031500000,
    })
  );

  // Renter creates another PENDING vacate request and cancels it cleanly
  const vacate2 = { ...vacatePayload, requestId: "vac_1_1700032000" };
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacate2.requestId).set(vacate2)
  );
  await assertSucceeds(
    renterDb.collection("users").doc(OWNER_UID).collection("vacate_requests").doc(vacate2.requestId).update({
      status: "CANCELLED",
      reviewedAt: 1700032500000,
    })
  );

  // Owner updates renter_links roomNumber seamlessly during Reassign / Shift Room
  await assertSucceeds(
    ownerDb.collection("renter_links").doc(RENTER_UID).set(
      {
        roomNumber: "105",
        updatedAt: 1700033000000,
      },
      { merge: true }
    )
  );
});



