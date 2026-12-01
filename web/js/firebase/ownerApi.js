import {
  collection,
  doc,
  setDoc,
  updateDoc,
  deleteDoc,
  onSnapshot,
  getDocs,
  query,
  where,
  writeBatch
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';
import { db } from './config.js';
import { cleanPropertyCode, formatPropertyCode, nextIntId, randomDocId, todayIsoDate } from '../utils/format.js';

let ownerUnsubs = [];

export function stopOwnerSync() {
  ownerUnsubs.forEach((u) => {
    try { u(); } catch {}
  });
  ownerUnsubs = [];
}

export function startOwnerSync(uid, store, notify) {
  stopOwnerSync();
  const userRef = doc(db, 'users', uid);

  ownerUnsubs.push(
    onSnapshot(userRef, (snap) => {
      if (snap.exists()) {
        store.profile = { ...(store.profile || {}), ...snap.data() };
        notify();
      }
    })
  );

  const watchCol = (colName, targetKey, sortFn = null) => {
    const unsub = onSnapshot(collection(db, 'users', uid, colName), (snap) => {
      const list = snap.docs.map((d) => ({ ...d.data(), _docId: d.id }));
      if (sortFn) list.sort(sortFn);
      store.owner[targetKey] = list;
      notify();
    });
    ownerUnsubs.push(unsub);
  };

  watchCol('rooms', 'rooms', (a, b) => String(a.roomNumber || '').localeCompare(String(b.roomNumber || ''), undefined, { numeric: true }));
  watchCol('renters', 'renters', (a, b) => String(a.roomNumber || '').localeCompare(String(b.roomNumber || ''), undefined, { numeric: true }));
  watchCol('bills', 'bills', (a, b) => Number(b.createdDate || 0) - Number(a.createdDate || 0));
  watchCol('payments', 'payments', (a, b) => Number(b.paymentDate || 0) - Number(a.paymentDate || 0));
  watchCol('expenses', 'expenses', (a, b) => Number(b.dateMs || 0) - Number(a.dateMs || 0));
  watchCol('past_renters', 'pastRenters', (a, b) => Number(b.endedDateMs || 0) - Number(a.endedDateMs || 0));
  watchCol('join_requests', 'joinRequests', (a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
  watchCol('meter_submissions', 'meterSubmissions', (a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
  watchCol('vacate_requests', 'vacateRequests', (a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
  watchCol('issues', 'issues', (a, b) => Number(b.updatedAt || b.createdAt || 0) - Number(a.updatedAt || a.createdAt || 0));
  watchCol('notices', 'notices', (a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));

  ownerUnsubs.push(
    onSnapshot(collection(db, 'users', uid, 'agreements'), (snap) => {
      const map = {};
      snap.docs.forEach((d) => {
        const data = d.data();
        map[Number(data.renterId || d.id)] = data;
      });
      store.owner.agreements = map;
      notify();
    })
  );
}

// ==================== OWNER PROFILE & PUBLIC LISTING ====================

export async function saveOwnerProfile(uid, { ownerName, ownerPhone, upiId, propertyCode }) {
  const now = Date.now();
  const payload = {
    ownerName: String(ownerName || '').trim().slice(0, 120),
    ownerPhone: String(ownerPhone || '').trim().slice(0, 30),
    upiId: String(upiId || '').trim().slice(0, 120),
    lastUpdated: now
  };
  await setDoc(doc(db, 'users', uid), payload, { merge: true });

  const clean = cleanPropertyCode(propertyCode);
  if (clean.length === 8) {
    await setDoc(
      doc(db, 'property_codes', clean),
      {
        ownerUid: uid,
        propertyCode: formatPropertyCode(clean),
        active: true,
        ownerName: payload.ownerName,
        upiId: payload.upiId,
        ownerPhone: payload.ownerPhone,
        updatedAt: now
      },
      { merge: true }
    );
  }
}

export async function saveOwnerPropertyLocationAndListing(uid, form, rooms, ownerName) {
  const now = Date.now();
  const profilePatch = {
    propertyTitle: String(form.propertyTitle || '').trim().slice(0, 120),
    propertyAddress: String(form.propertyAddress || '').trim().slice(0, 300),
    propertyLandmark: String(form.propertyLandmark || '').trim().slice(0, 150),
    propertyCity: String(form.propertyCity || '').trim().slice(0, 100),
    propertyPincode: String(form.propertyPincode || '').trim().slice(0, 16),
    propertyContactPhone: String(form.propertyContactPhone || '').trim().slice(0, 30),
    isPubliclyListed: Boolean(form.isPubliclyListed),
    allowPublicContact: Boolean(form.allowPublicContact),
    locationUpdatedAt: now,
    lastUpdated: now
  };
  await setDoc(doc(db, 'users', uid), profilePatch, { merge: true });

  const vacantRooms = (rooms || []).filter((r) => !r.isOccupied);
  const rents = vacantRooms.map((r) => Number(r.defaultMonthlyRent || 0)).filter((v) => v > 0);
  const summary = vacantRooms
    .slice(0, 12)
    .map((r) => `Room ${r.roomNumber} (₹${Number(r.defaultMonthlyRent || 0)})`)
    .join(', ')
    .slice(0, 2900);

  if (profilePatch.isPubliclyListed) {
    await setDoc(doc(db, 'public_properties', uid), {
      ownerUid: uid,
      propertyTitle: profilePatch.propertyTitle || `${ownerName}'s Property`,
      ownerName: String(ownerName || 'Property Owner').slice(0, 120),
      contactPhone: profilePatch.allowPublicContact ? profilePatch.propertyContactPhone : '',
      allowPublicContact: profilePatch.allowPublicContact,
      addressLine: profilePatch.propertyAddress,
      landmark: profilePatch.propertyLandmark,
      city: profilePatch.propertyCity,
      cityLower: profilePatch.propertyCity.toLowerCase(),
      pincode: profilePatch.propertyPincode,
      vacantRoomsCount: vacantRooms.length,
      totalRoomsCount: (rooms || []).length,
      minRent: rents.length ? Math.min(...rents) : 0,
      maxRent: rents.length ? Math.max(...rents) : 0,
      electricityUnitRate: Number(vacantRooms[0]?.electricityUnitRate || rooms[0]?.electricityUnitRate || 10),
      vacantRoomsSummary: summary,
      isPubliclyListed: true,
      updatedAt: now
    });
  } else {
    try { await deleteDoc(doc(db, 'public_properties', uid)); } catch {}
  }
}

// ==================== ROOMS ====================

export async function saveRoom(uid, roomData, existingRooms = []) {
  const id = Number(roomData.id) > 0 ? Math.trunc(Number(roomData.id)) : nextIntId(existingRooms);
  const payload = {
    id,
    roomNumber: String(roomData.roomNumber || '').trim().slice(0, 40),
    floor: String(roomData.floor || 'Ground Floor').trim().slice(0, 60),
    defaultMonthlyRent: Number(roomData.defaultMonthlyRent || 0),
    defaultWaterBill: Number(roomData.defaultWaterBill || 0),
    electricityUnitRate: Number(roomData.electricityUnitRate || 10),
    isOccupied: Boolean(roomData.isOccupied)
  };
  await setDoc(doc(db, 'users', uid, 'rooms', String(id)), payload);
  return payload;
}

export async function deleteRoom(uid, roomId) {
  await deleteDoc(doc(db, 'users', uid, 'rooms', String(roomId)));
}

// ==================== RENTERS ====================

export async function saveRenter(uid, renterData, existingRenters = [], rooms = []) {
  const id = Number(renterData.id) > 0 ? Math.trunc(Number(renterData.id)) : nextIntId(existingRenters);
  const roomNum = String(renterData.roomNumber || '').trim().slice(0, 40);
  const matchedRoom = rooms.find((r) => String(r.roomNumber).toLowerCase() === roomNum.toLowerCase());

  const payload = {
    id,
    fullName: String(renterData.fullName || '').trim().slice(0, 120),
    mobileNumber: String(renterData.mobileNumber || '').trim().slice(0, 30),
    emergencyContact: String(renterData.emergencyContact || '').trim().slice(0, 30),
    photoUri: renterData.photoUri || null,
    meterPhotoUri: renterData.meterPhotoUri || null,
    roomId: matchedRoom ? Number(matchedRoom.id) : Number(renterData.roomId || 0),
    roomNumber: roomNum,
    monthlyRent: Math.max(0, Number(renterData.monthlyRent || 0)),
    moveInDate: String(renterData.moveInDate || todayIsoDate()).slice(0, 40),
    totalSecurityAgreed: Number(renterData.totalSecurityAgreed || 0),
    securityPaid: Number(renterData.securityPaid || 0),
    securityPaidDate: String(renterData.securityPaidDate || '').slice(0, 40),
    securityPromiseDate: String(renterData.securityPromiseDate || '').slice(0, 40),
    initialElectricityMeter: Number(renterData.initialElectricityMeter || 0),
    electricityUnitRate: Number(renterData.electricityUnitRate || matchedRoom?.electricityUnitRate || 10),
    fixedWaterCharge: Number(renterData.fixedWaterCharge || matchedRoom?.defaultWaterBill || 0),
    rentCycleType: String(renterData.rentCycleType || 'MONTHLY_FIRST').slice(0, 30),
    isUtilitiesEnabled: renterData.isUtilitiesEnabled !== false,
    tenantCategory: String(renterData.tenantCategory || 'BACHELOR').slice(0, 40),
    familyAadharNumber: String(renterData.familyAadharNumber || '').slice(0, 30),
    familyAadharPhotoUri: renterData.familyAadharPhotoUri || null,
    familyAadharBackPhotoUri: renterData.familyAadharBackPhotoUri || null,
    villageStreet: String(renterData.villageStreet || '').slice(0, 200),
    postOffice: String(renterData.postOffice || '').slice(0, 100),
    policeStation: String(renterData.policeStation || '').slice(0, 100),
    district: String(renterData.district || '').slice(0, 100),
    stateName: String(renterData.stateName || '').slice(0, 100),
    pincode: String(renterData.pincode || '').slice(0, 20),
    roommatesInfo: String(renterData.roommatesInfo || '').slice(0, 2000),
    totalFamilyMembers: Math.trunc(Number(renterData.totalFamilyMembers || 1)),
    currentDueBalance: Number(renterData.currentDueBalance || 0),
    status: String(renterData.status || 'ACTIVE').slice(0, 30),
    linkedRenterUid: renterData.linkedRenterUid || null,
    linkedRenterEmail: renterData.linkedRenterEmail || null,
    linkStatus: renterData.linkStatus || (renterData.linkedRenterUid ? 'ACTIVE' : 'UNLINKED'),
    plannedLeaveDate: renterData.plannedLeaveDate || null,
    kycUpdatedAt: Number(renterData.kycUpdatedAt || Date.now())
  };

  await setDoc(doc(db, 'users', uid, 'renters', String(id)), payload);

  // Mark room occupied automatically
  if (matchedRoom && !matchedRoom.isOccupied) {
    await saveRoom(uid, { ...matchedRoom, isOccupied: true }, rooms);
  }
  return payload;
}

export async function archiveAndRemoveRenter(uid, renter, { rooms = [], pastRenters = [], totalPaid = 0 } = {}) {
  const pastId = nextIntId(pastRenters);
  const now = Date.now();
  const address = [renter.villageStreet, renter.district, renter.stateName, renter.pincode].filter(Boolean).join(', ');

  await setDoc(doc(db, 'users', uid, 'past_renters', String(pastId)), {
    id: pastId,
    roomNumber: String(renter.roomNumber || '').slice(0, 40),
    name: String(renter.fullName || '').slice(0, 120),
    mobileNumber: String(renter.mobileNumber || '').slice(0, 30),
    aadharNumber: String(renter.familyAadharNumber || '').slice(0, 30),
    address: address.slice(0, 500),
    startDate: String(renter.moveInDate || '').slice(0, 40),
    endDate: todayIsoDate(),
    endedDateMs: now,
    totalRentIncludingElectricity: Number(totalPaid || 0)
  });

  if (renter.linkedRenterUid) {
    try {
      await updateDoc(doc(db, 'renter_links', renter.linkedRenterUid), {
        status: 'VACATED',
        updatedAt: now
      });
    } catch {}
  }

  await deleteDoc(doc(db, 'users', uid, 'renters', String(renter.id)));

  const matchedRoom = rooms.find((r) => String(r.roomNumber) === String(renter.roomNumber));
  if (matchedRoom) {
    await saveRoom(uid, { ...matchedRoom, isOccupied: false }, rooms);
  }
}

export async function deletePastRenter(uid, pastId) {
  await deleteDoc(doc(db, 'users', uid, 'past_renters', String(pastId)));
}

// ==================== BILLS & PAYMENTS ====================

export async function generateBill(uid, renter, form, existingBills = []) {
  const id = nextIntId(existingBills);
  const prevElec = Number(form.previousElectricityMeter || 0);
  const currElec = Number(form.currentElectricityMeter || prevElec);
  const units = Math.max(0, currElec - prevElec);
  const unitRate = Number(form.unitRate ?? renter.electricityUnitRate ?? 10);
  const elecCost = Number((units * unitRate).toFixed(2));
  const rentAmount = Math.max(0, Number(form.rentAmount ?? renter.monthlyRent ?? 0));
  const waterCharge = Math.max(0, Number(form.waterCharge ?? renter.fixedWaterCharge ?? 0));
  const otherCharge = Math.max(0, Number(form.otherCharge || 0));
  const totalBillAmount = Number((rentAmount + elecCost + waterCharge + otherCharge).toFixed(2));

  const bill = {
    id,
    renterId: Math.trunc(Number(renter.id)),
    renterName: String(renter.fullName || '').slice(0, 120),
    roomNumber: String(renter.roomNumber || '').slice(0, 40),
    billMonthYear: String(form.billMonthYear || '').trim().slice(0, 60),
    rentAmount,
    previousElectricityMeter: prevElec,
    currentElectricityMeter: currElec,
    electricityUnits: units,
    electricityCost: elecCost,
    waterCharge,
    otherCharge,
    otherNote: String(form.otherNote || '').trim().slice(0, 500),
    totalBillAmount,
    paidAmount: 0,
    status: totalBillAmount <= 0 ? 'PAID' : 'UNPAID',
    createdDate: Date.now(),
    dueDate: String(form.dueDate || '').slice(0, 40),
    billingPeriod: String(form.billingPeriod || form.billMonthYear || '').slice(0, 120),
    previousDueAmount: Number(renter.currentDueBalance || 0),
    advanceAdjusted: 0,
    billType: String(form.billType || 'FULL_BILL').slice(0, 30),
    meterPhotoUri: form.meterPhotoUri ? String(form.meterPhotoUri).slice(0, 1950) : null,
    generatedBy: String(form.generatedBy || 'OWNER').slice(0, 30),
    submissionId: form.submissionId || null
  };

  await setDoc(doc(db, 'users', uid, 'bills', String(id)), bill);

  // Update renter's currentDueBalance & latest meter reading
  const updatedRenter = {
    ...renter,
    currentDueBalance: Number((Number(renter.currentDueBalance || 0) + totalBillAmount).toFixed(2)),
    initialElectricityMeter: currElec > prevElec ? currElec : Number(renter.initialElectricityMeter || 0)
  };
  await setDoc(doc(db, 'users', uid, 'renters', String(renter.id)), sanitizeRenterForWrite(updatedRenter));
  return bill;
}

export async function recordOwnerPayment(uid, renter, { amountPaid, paymentMode, bill, transactionRef, remarks }, existingPayments = []) {
  const amt = Number(amountPaid);
  if (!(amt > 0 && amt <= 500000)) throw new Error('Enter a valid amount between ₹1 and ₹5,00,000');

  const id = nextIntId(existingPayments);
  const now = Date.now();
  const formatted = new Date(now).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });

  const payment = {
    id,
    renterId: Math.trunc(Number(renter.id)),
    renterUid: renter.linkedRenterUid || null,
    renterName: String(renter.fullName || '').slice(0, 120),
    roomNumber: String(renter.roomNumber || '').slice(0, 40),
    amountPaid: amt,
    paymentMode: ['UPI', 'CASH', 'BANK_TRANSFER', 'CHEQUE', 'REFUND', 'OTHER'].includes(paymentMode) ? paymentMode : 'CASH',
    paymentDate: now,
    paymentDateFormatted: formatted,
    billId: bill ? Math.trunc(Number(bill.id)) : null,
    remarks: String(remarks || '').trim().slice(0, 500),
    transactionRef: String(transactionRef || '').trim().slice(0, 128),
    paidBy: 'OWNER',
    billMonthYear: bill?.billMonthYear || '',
    billingPeriod: bill?.billingPeriod || ''
  };

  await setDoc(doc(db, 'users', uid, 'payments', String(id)), payment);

  if (bill) {
    const newPaid = Math.min(Number(bill.totalBillAmount || 0), Number((Number(bill.paidAmount || 0) + amt).toFixed(2)));
    const newStatus = newPaid >= Number(bill.totalBillAmount || 0) ? 'PAID' : 'PARTIAL';
    await setDoc(doc(db, 'users', uid, 'bills', String(bill.id)), {
      ...sanitizeBillForWrite(bill),
      paidAmount: newPaid,
      status: newStatus
    });
  }

  const nextBalance = Number((Number(renter.currentDueBalance || 0) - amt).toFixed(2));
  await setDoc(doc(db, 'users', uid, 'renters', String(renter.id)), sanitizeRenterForWrite({
    ...renter,
    currentDueBalance: nextBalance
  }));

  return payment;
}

export async function deleteBill(uid, bill, renter) {
  await deleteDoc(doc(db, 'users', uid, 'bills', String(bill.id)));
  if (renter) {
    const unpaid = Math.max(0, Number(bill.totalBillAmount || 0) - Number(bill.paidAmount || 0));
    const nextBalance = Math.max(0, Number((Number(renter.currentDueBalance || 0) - unpaid).toFixed(2)));
    await setDoc(doc(db, 'users', uid, 'renters', String(renter.id)), sanitizeRenterForWrite({
      ...renter,
      currentDueBalance: nextBalance
    }));
  }
}

// ==================== EXPENSES ====================

export async function addExpense(uid, { amount, category, notes }, existingExpenses = []) {
  const id = nextIntId(existingExpenses);
  const now = Date.now();
  const payload = {
    id,
    amount: Math.max(0, Number(amount || 0)),
    category: String(category || 'Maintenance').trim().slice(0, 80),
    notes: String(notes || '').trim().slice(0, 500),
    dateMs: now,
    dateFormatted: new Date(now).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })
  };
  await setDoc(doc(db, 'users', uid, 'expenses', String(id)), payload);
  return payload;
}

export async function deleteExpense(uid, expenseId) {
  await deleteDoc(doc(db, 'users', uid, 'expenses', String(expenseId)));
}

// ==================== APPROVALS (JOIN / METER / VACATE) ====================

export async function approveJoinRequest(uid, joinReq, { roomNumber, monthlyRent, existingRenterId, ownerName, existingRenters, rooms }) {
  const now = Date.now();
  let linkedRenter;

  if (existingRenterId) {
    const existing = existingRenters.find((r) => Number(r.id) === Number(existingRenterId));
    if (!existing) throw new Error('Selected existing renter not found');
    linkedRenter = await saveRenter(uid, {
      ...existing,
      linkedRenterUid: joinReq.renterUid,
      linkedRenterEmail: joinReq.renterEmail || '',
      linkStatus: 'ACTIVE'
    }, existingRenters, rooms);
  } else {
    linkedRenter = await saveRenter(uid, {
      fullName: joinReq.renterName,
      mobileNumber: joinReq.renterPhone || '',
      emergencyContact: joinReq.emergencyContact || '',
      photoUri: joinReq.photoUri || null,
      roomNumber: roomNumber || joinReq.requestedRoom || '101',
      monthlyRent: Number(monthlyRent || 0),
      moveInDate: joinReq.moveInDate || todayIsoDate(),
      totalSecurityAgreed: Number(joinReq.totalSecurityAgreed || 0),
      securityPaid: Number(joinReq.securityPaid || 0),
      initialElectricityMeter: Number(joinReq.initialElectricityMeter || 0),
      tenantCategory: joinReq.tenantCategory || 'BACHELOR',
      totalFamilyMembers: Number(joinReq.totalFamilyMembers || 1),
      roommatesInfo: joinReq.roommatesInfo || '',
      familyAadharNumber: joinReq.familyAadharNumber || '',
      villageStreet: joinReq.villageStreet || '',
      district: joinReq.district || '',
      stateName: joinReq.stateName || '',
      pincode: joinReq.pincode || '',
      currentDueBalance: 0,
      status: 'ACTIVE',
      linkedRenterUid: joinReq.renterUid,
      linkedRenterEmail: joinReq.renterEmail || '',
      linkStatus: 'ACTIVE'
    }, existingRenters, rooms);
  }

  await setDoc(doc(db, 'renter_links', joinReq.renterUid), {
    renterUid: joinReq.renterUid,
    renterEmail: joinReq.renterEmail || '',
    renterName: linkedRenter.fullName,
    ownerUid: uid,
    ownerName: ownerName || 'Property Owner',
    renterId: Math.trunc(Number(linkedRenter.id)),
    roomNumber: linkedRenter.roomNumber,
    status: 'ACTIVE',
    linkedAt: now,
    updatedAt: now
  });

  await updateDoc(doc(db, 'users', uid, 'join_requests', joinReq.requestId), {
    status: 'APPROVED',
    linkedRenterId: Math.trunc(Number(linkedRenter.id)),
    assignedRoom: linkedRenter.roomNumber,
    reviewedAt: now
  });
}

export async function rejectJoinRequest(uid, requestId, reason = 'Declined by owner') {
  await updateDoc(doc(db, 'users', uid, 'join_requests', requestId), {
    status: 'REJECTED',
    rejectionReason: String(reason || 'Declined by owner').slice(0, 400),
    reviewedAt: Date.now()
  });
}

export async function approveMeterSubmission(uid, sub, renter, existingBills = []) {
  const bill = await generateBill(uid, renter, {
    billMonthYear: sub.billMonthYear,
    rentAmount: Number(sub.monthlyRent ?? renter.monthlyRent ?? 0),
    previousElectricityMeter: Number(sub.previousReading || 0),
    currentElectricityMeter: Number(sub.currentReading || 0),
    unitRate: Number(sub.unitRate ?? renter.electricityUnitRate ?? 10),
    waterCharge: Number(sub.fixedWaterCharge ?? renter.fixedWaterCharge ?? 0),
    otherCharge: 0,
    otherNote: sub.note || '',
    billType: sub.billType || 'FULL_BILL',
    billingPeriod: sub.billingPeriod || sub.billMonthYear,
    generatedBy: 'RENTER_SUBMISSION',
    submissionId: sub.submissionId
  }, existingBills);

  await updateDoc(doc(db, 'users', uid, 'meter_submissions', sub.submissionId), {
    status: 'APPROVED',
    approvedBillId: Math.trunc(Number(bill.id)),
    reviewedAt: Date.now()
  });
  return bill;
}

export async function rejectMeterSubmission(uid, submissionId, reason = 'Invalid reading') {
  await updateDoc(doc(db, 'users', uid, 'meter_submissions', submissionId), {
    status: 'REJECTED',
    rejectionReason: String(reason || 'Invalid reading').slice(0, 400),
    reviewedAt: Date.now()
  });
}

export async function reviewVacateRequest(uid, reqItem, approve, ownerNote, context) {
  await updateDoc(doc(db, 'users', uid, 'vacate_requests', reqItem.requestId), {
    status: approve ? 'APPROVED' : 'DECLINED',
    ownerNote: String(ownerNote || '').trim().slice(0, 400),
    reviewedAt: Date.now()
  });

  if (approve && context?.renter) {
    await archiveAndRemoveRenter(uid, context.renter, {
      rooms: context.rooms,
      pastRenters: context.pastRenters,
      totalPaid: context.totalPaid || 0
    });
  }
}

// ==================== AGREEMENTS, ISSUES & NOTICES ====================

export async function saveRentAgreement(uid, renter, { fileName, pdfBase64, fileSizeBytes, startDate, endDate, noticePeriod, notes }) {
  const now = Date.now();
  const payload = {
    renterId: Math.trunc(Number(renter.id)),
    ownerUid: uid,
    renterName: String(renter.fullName || '').slice(0, 120),
    roomNumber: String(renter.roomNumber || '').slice(0, 40),
    fileName: String(fileName || 'Rent_Agreement.pdf').slice(0, 140),
    mimeType: 'application/pdf',
    pageCount: 1,
    fileSizeBytes: Number(fileSizeBytes || 0),
    pdfBase64: String(pdfBase64 || '').slice(0, 845000),
    startDate: String(startDate || '').slice(0, 40),
    endDate: String(endDate || '').slice(0, 40),
    endDateMs: endDate ? new Date(endDate).getTime() || 0 : 0,
    noticePeriod: String(noticePeriod || '30 days').slice(0, 60),
    notes: String(notes || '').slice(0, 500),
    uploadedAt: now,
    updatedAt: now,
    renterAcknowledged: false,
    acknowledgedAt: 0
  };
  await setDoc(doc(db, 'users', uid, 'agreements', String(renter.id)), payload);
  return payload;
}

export async function deleteRentAgreement(uid, renterId) {
  await deleteDoc(doc(db, 'users', uid, 'agreements', String(renterId)));
}

export async function updateTenantIssue(uid, issueId, status, ownerReply) {
  const now = Date.now();
  await updateDoc(doc(db, 'users', uid, 'issues', issueId), {
    status,
    ownerReply: String(ownerReply || '').trim().slice(0, 600),
    updatedAt: now,
    resolvedAt: status === 'RESOLVED' ? now : 0
  });
}

export async function sendOwnerNotice(uid, { ownerName, title, message, priority, targetType, targetRenter }) {
  const noticeId = randomDocId('notice');
  const payload = {
    noticeId,
    ownerUid: uid,
    ownerName: String(ownerName || 'Property Owner').slice(0, 120),
    title: String(title || '').trim().slice(0, 140),
    message: String(message || '').trim().slice(0, 1500),
    priority: ['GENERAL', 'IMPORTANT', 'URGENT'].includes(priority) ? priority : 'GENERAL',
    targetType: targetType === 'PERSONAL' ? 'PERSONAL' : 'ALL',
    targetRenterId: targetType === 'PERSONAL' && targetRenter ? Math.trunc(Number(targetRenter.id)) : null,
    targetRenterName: targetType === 'PERSONAL' && targetRenter ? String(targetRenter.fullName || '').slice(0, 120) : '',
    targetRoomNumber: targetType === 'PERSONAL' && targetRenter ? String(targetRenter.roomNumber || '').slice(0, 40) : '',
    createdAt: Date.now()
  };
  await setDoc(doc(db, 'users', uid, 'notices', noticeId), payload);
  return payload;
}

export async function deleteOwnerNotice(uid, noticeId) {
  await deleteDoc(doc(db, 'users', uid, 'notices', noticeId));
}

// ==================== RULE-SAFE SANITIZERS ====================

function sanitizeRenterForWrite(r) {
  const allowed = [
    'id', 'fullName', 'mobileNumber', 'emergencyContact', 'photoUri', 'meterPhotoUri',
    'roomId', 'roomNumber', 'monthlyRent', 'moveInDate', 'totalSecurityAgreed',
    'securityPaid', 'securityPaidDate', 'securityPromiseDate', 'initialElectricityMeter',
    'electricityUnitRate', 'fixedWaterCharge', 'rentCycleType', 'isUtilitiesEnabled',
    'tenantCategory', 'familyAadharNumber', 'familyAadharPhotoUri', 'familyAadharBackPhotoUri',
    'villageStreet', 'postOffice', 'policeStation', 'district', 'stateName', 'pincode',
    'roommatesInfo', 'totalFamilyMembers', 'currentDueBalance', 'status',
    'linkedRenterUid', 'linkedRenterEmail', 'linkStatus', 'plannedLeaveDate', 'kycUpdatedAt'
  ];
  const out = {};
  allowed.forEach((k) => {
    if (r[k] !== undefined) out[k] = r[k];
  });
  out.id = Math.trunc(Number(out.id));
  return out;
}

function sanitizeBillForWrite(b) {
  const allowed = [
    'id', 'renterId', 'renterName', 'roomNumber', 'billMonthYear', 'rentAmount',
    'previousElectricityMeter', 'currentElectricityMeter', 'electricityUnits',
    'electricityCost', 'waterCharge', 'otherCharge', 'otherNote', 'totalBillAmount',
    'paidAmount', 'status', 'createdDate', 'dueDate', 'billingPeriod',
    'previousDueAmount', 'advanceAdjusted', 'billType', 'meterPhotoUri',
    'generatedBy', 'submissionId'
  ];
  const out = {};
  allowed.forEach((k) => {
    if (b[k] !== undefined) out[k] = b[k];
  });
  out.id = Math.trunc(Number(out.id));
  out.renterId = Math.trunc(Number(out.renterId));
  return out;
}
