import {
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  onSnapshot,
  query,
  where
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';
import { db } from './config.js';
import { cleanPropertyCode, nextIntId, randomDocId } from '../utils/format.js';

let renterRootUnsubs = [];
let linkedUnsubs = [];
let attachedOwnerUid = null;
let attachedRenterId = null;

function stopLinkedUnsubs() {
  linkedUnsubs.forEach((u) => { try { u(); } catch {} });
  linkedUnsubs = [];
  attachedOwnerUid = null;
  attachedRenterId = null;
}

export function stopRenterSync() {
  stopLinkedUnsubs();
  renterRootUnsubs.forEach((u) => { try { u(); } catch {} });
  renterRootUnsubs = [];
}

export function startRenterSync(uid, store, notify) {
  stopRenterSync();

  let broadcastNotices = [];
  let personalNotices = [];
  const mergeNotices = () => {
    const map = new Map();
    [...broadcastNotices, ...personalNotices].forEach((n) => map.set(n.noticeId || n._docId, n));
    store.renter.notices = Array.from(map.values()).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
    notify();
  };

  let joinDocUnsub = null;

  // Watch renter profile & active join request pointer
  renterRootUnsubs.push(
    onSnapshot(doc(db, 'users', uid), (snap) => {
      const data = snap.exists() ? snap.data() : null;
      store.profile = data ? { ...(store.profile || {}), ...data } : store.profile;

      if (joinDocUnsub) {
        try { joinDocUnsub(); } catch {}
        joinDocUnsub = null;
      }
      if (data?.activeJoinRequestOwnerUid && data?.activeJoinRequestId) {
        joinDocUnsub = onSnapshot(
          doc(db, 'users', data.activeJoinRequestOwnerUid, 'join_requests', data.activeJoinRequestId),
          (jSnap) => {
            store.renter.activeJoinRequest = jSnap.exists() ? jSnap.data() : null;
            notify();
          }
        );
      } else {
        store.renter.activeJoinRequest = null;
      }
      notify();
    })
  );

  renterRootUnsubs.push(() => {
    if (joinDocUnsub) try { joinDocUnsub(); } catch {}
  });

  // Watch canonical renter_links/{uid}
  renterRootUnsubs.push(
    onSnapshot(doc(db, 'renter_links', uid), (linkSnap) => {
      const link = linkSnap.exists() ? linkSnap.data() : null;
      store.renter.linkInfo = link;

      if (!link || (link.status !== 'ACTIVE' && link.status !== 'VACATED')) {
        stopLinkedUnsubs();
        store.renter.ownerProfile = null;
        store.renter.linkedRenter = null;
        store.renter.bills = [];
        store.renter.payments = [];
        store.renter.meterSubmissions = [];
        store.renter.agreement = null;
        store.renter.issues = [];
        store.renter.notices = [];
        store.renter.vacateRequests = [];
        notify();
        return;
      }

      if (attachedOwnerUid === link.ownerUid && attachedRenterId === Number(link.renterId)) {
        notify();
        return;
      }

      stopLinkedUnsubs();
      attachedOwnerUid = link.ownerUid;
      attachedRenterId = Math.trunc(Number(link.renterId));
      const ownerUid = link.ownerUid;
      const renterId = attachedRenterId;

      linkedUnsubs.push(
        onSnapshot(doc(db, 'users', ownerUid), (oSnap) => {
          store.renter.ownerProfile = oSnap.exists() ? oSnap.data() : null;
          notify();
        })
      );

      linkedUnsubs.push(
        onSnapshot(doc(db, 'users', ownerUid, 'renters', String(renterId)), (rSnap) => {
          store.renter.linkedRenter = rSnap.exists() ? rSnap.data() : null;
          notify();
        })
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'bills'), where('renterId', '==', renterId)),
          (snap) => {
            store.renter.bills = snap.docs
              .map((d) => d.data())
              .sort((a, b) => Number(b.createdDate || 0) - Number(a.createdDate || 0));
            notify();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'payments'), where('renterId', '==', renterId)),
          (snap) => {
            store.renter.payments = snap.docs
              .map((d) => d.data())
              .sort((a, b) => Number(b.paymentDate || 0) - Number(a.paymentDate || 0));
            notify();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'meter_submissions'), where('renterUid', '==', uid)),
          (snap) => {
            store.renter.meterSubmissions = snap.docs
              .map((d) => d.data())
              .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
            notify();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(doc(db, 'users', ownerUid, 'agreements', String(renterId)), (aSnap) => {
          store.renter.agreement = aSnap.exists() ? aSnap.data() : null;
          notify();
        })
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'issues'), where('renterUid', '==', uid)),
          (snap) => {
            store.renter.issues = snap.docs
              .map((d) => d.data())
              .sort((a, b) => Number(b.updatedAt || b.createdAt || 0) - Number(a.updatedAt || a.createdAt || 0));
            notify();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'notices'), where('targetType', '==', 'ALL')),
          (snap) => {
            broadcastNotices = snap.docs.map((d) => ({ ...d.data(), _docId: d.id }));
            mergeNotices();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'notices'), where('targetRenterId', '==', renterId)),
          (snap) => {
            personalNotices = snap.docs.map((d) => ({ ...d.data(), _docId: d.id }));
            mergeNotices();
          }
        )
      );

      linkedUnsubs.push(
        onSnapshot(
          query(collection(db, 'users', ownerUid, 'vacate_requests'), where('renterUid', '==', uid)),
          (snap) => {
            store.renter.vacateRequests = snap.docs
              .map((d) => d.data())
              .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
            notify();
          }
        )
      );
    })
  );
}

// ==================== JOIN PROPERTY ====================

export async function lookupOwnerByPropertyCode(rawCode) {
  const clean = cleanPropertyCode(rawCode);
  if (clean.length !== 8) throw new Error('Enter a valid 8-character Property Code (e.g. 4829-XKMP)');
  const snap = await getDoc(doc(db, 'property_codes', clean));
  if (!snap.exists()) throw new Error('No property found for this code.');
  const data = snap.data();
  if (!data.active || !data.ownerUid) throw new Error('This property code is no longer active.');
  return data;
}

export async function submitJoinRequest(user, propertyPreview, form) {
  const requestId = randomDocId('join');
  const now = Date.now();
  const payload = {
    requestId,
    ownerUid: propertyPreview.ownerUid,
    propertyCode: propertyPreview.propertyCode || '',
    renterUid: user.uid,
    renterName: String(form.renterName || user.displayName || 'Renter').trim().slice(0, 120),
    renterEmail: user.email || '',
    renterPhone: String(form.renterPhone || '').trim().slice(0, 30),
    requestedRoom: String(form.requestedRoom || '').trim().slice(0, 40),
    status: 'PENDING',
    createdAt: now,
    tenantCategory: String(form.tenantCategory || 'BACHELOR').slice(0, 40),
    totalFamilyMembers: Math.trunc(Number(form.totalFamilyMembers || 1)),
    familyAadharNumber: String(form.familyAadharNumber || '').trim().slice(0, 30),
    villageStreet: String(form.villageStreet || '').trim().slice(0, 200),
    district: String(form.district || '').trim().slice(0, 100),
    stateName: String(form.stateName || '').trim().slice(0, 100),
    pincode: String(form.pincode || '').trim().slice(0, 20)
  };
  await setDoc(doc(db, 'users', propertyPreview.ownerUid, 'join_requests', requestId), payload);
  await setDoc(doc(db, 'users', user.uid), {
    renterName: payload.renterName,
    renterPhone: payload.renterPhone,
    activeJoinRequestId: requestId,
    activeJoinRequestOwnerUid: propertyPreview.ownerUid,
    lastUpdated: now
  }, { merge: true });
  return payload;
}

export async function cancelJoinRequest(uid, ownerUid, requestId) {
  await deleteDoc(doc(db, 'users', ownerUid, 'join_requests', requestId));
  await setDoc(doc(db, 'users', uid), {
    activeJoinRequestId: null,
    activeJoinRequestOwnerUid: null,
    lastUpdated: Date.now()
  }, { merge: true });
}

// ==================== METER SUBMISSION ====================

export async function submitRenterMeterReading(user, linkInfo, linkedRenter, form) {
  const submissionId = randomDocId('meter');
  const prev = Number(form.previousReading ?? linkedRenter?.initialElectricityMeter ?? 0);
  const curr = Number(form.currentReading || 0);
  if (curr < prev) throw new Error('Current reading cannot be less than previous reading.');

  const unitRate = Number(linkedRenter?.electricityUnitRate ?? 10);
  const units = Math.max(0, curr - prev);
  const elecCost = Number((units * unitRate).toFixed(2));
  const water = Number(linkedRenter?.fixedWaterCharge ?? 0);
  const rent = form.billType === 'ELECTRICITY_ONLY' ? 0 : Number(linkedRenter?.monthlyRent ?? 0);
  const estimatedTotal = Number((rent + elecCost + water).toFixed(2));

  const payload = {
    submissionId,
    ownerUid: linkInfo.ownerUid,
    renterUid: user.uid,
    renterId: Math.trunc(Number(linkInfo.renterId)),
    renterName: String(linkedRenter?.fullName || linkInfo.renterName || user.displayName || '').slice(0, 120),
    roomNumber: String(linkedRenter?.roomNumber || linkInfo.roomNumber || '').slice(0, 40),
    billMonthYear: String(form.billMonthYear || '').trim().slice(0, 60),
    previousReading: prev,
    currentReading: curr,
    unitRate,
    fixedWaterCharge: water,
    monthlyRent: rent,
    calculatedElectricityCost: elecCost,
    estimatedTotal,
    billType: form.billType === 'ELECTRICITY_ONLY' ? 'ELECTRICITY_ONLY' : 'FULL_BILL',
    billingPeriod: String(form.billMonthYear || '').trim().slice(0, 120),
    note: String(form.note || '').trim().slice(0, 500),
    meterPhotoBase64: form.meterPhotoBase64 ? String(form.meterPhotoBase64).slice(0, 880000) : null,
    status: 'PENDING',
    createdAt: Date.now()
  };

  await setDoc(doc(db, 'users', linkInfo.ownerUid, 'meter_submissions', submissionId), payload);
  return payload;
}

// ==================== RENTER SELF PAYMENT ====================

export async function recordRenterSelfPayment(user, linkInfo, linkedRenter, { amountPaid, paymentMode, bill, transactionRef, remarks }, existingPayments = []) {
  const amt = Number(amountPaid);
  if (!(amt > 0 && amt <= 500000)) throw new Error('Amount must be between ₹1 and ₹5,00,000');

  const id = nextIntId(existingPayments);
  const now = Date.now();
  const formatted = new Date(now).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
  const mode = ['UPI', 'CASH', 'BANK_TRANSFER'].includes(paymentMode) ? paymentMode : 'UPI';

  const payment = {
    id,
    renterId: Math.trunc(Number(linkInfo.renterId)),
    renterUid: user.uid,
    renterName: String(linkedRenter?.fullName || linkInfo.renterName || '').slice(0, 120),
    roomNumber: String(linkedRenter?.roomNumber || linkInfo.roomNumber || '').slice(0, 40),
    amountPaid: amt,
    paymentMode: mode,
    paymentDate: now,
    paymentDateFormatted: formatted,
    billId: bill ? Math.trunc(Number(bill.id)) : null,
    remarks: String(remarks || 'Paid via Web Portal').trim().slice(0, 500),
    transactionRef: String(transactionRef || '').trim().slice(0, 128),
    paidBy: 'RENTER_APP',
    billMonthYear: bill?.billMonthYear || '',
    billingPeriod: bill?.billingPeriod || ''
  };

  await setDoc(doc(db, 'users', linkInfo.ownerUid, 'payments', String(id)), payment);

  if (bill && bill.status !== 'PAID') {
    const newPaid = Math.min(Number(bill.totalBillAmount || 0), Number((Number(bill.paidAmount || 0) + amt).toFixed(2)));
    const newStatus = newPaid >= Number(bill.totalBillAmount || 0) ? 'PAID' : 'PARTIAL';
    if (newPaid > Number(bill.paidAmount || 0)) {
      await updateDoc(doc(db, 'users', linkInfo.ownerUid, 'bills', String(bill.id)), {
        paidAmount: newPaid,
        status: newStatus
      });
    }
  }

  const curDue = Number(linkedRenter?.currentDueBalance || 0);
  if (curDue > 0) {
    const nextDue = Math.max(0, Number((curDue - amt).toFixed(2)));
    if (nextDue < curDue) {
      await updateDoc(doc(db, 'users', linkInfo.ownerUid, 'renters', String(linkInfo.renterId)), {
        currentDueBalance: nextDue
      });
    }
  }

  return payment;
}

// ==================== KYC, AGREEMENT, ISSUES, VACATE & NEARBY ====================

export async function updateRenterKycProfile(uid, linkInfo, form) {
  const now = Date.now();
  const kycPatch = {
    fullName: String(form.fullName || '').trim().slice(0, 120),
    mobileNumber: String(form.mobileNumber || '').trim().slice(0, 30),
    emergencyContact: String(form.emergencyContact || '').trim().slice(0, 30),
    tenantCategory: String(form.tenantCategory || 'BACHELOR').slice(0, 40),
    familyAadharNumber: String(form.familyAadharNumber || '').trim().slice(0, 30),
    villageStreet: String(form.villageStreet || '').trim().slice(0, 200),
    postOffice: String(form.postOffice || '').trim().slice(0, 100),
    policeStation: String(form.policeStation || '').trim().slice(0, 100),
    district: String(form.district || '').trim().slice(0, 100),
    stateName: String(form.stateName || '').trim().slice(0, 100),
    pincode: String(form.pincode || '').trim().slice(0, 20),
    totalFamilyMembers: Math.trunc(Number(form.totalFamilyMembers || 1)),
    roommatesInfo: String(form.roommatesInfo || '').trim().slice(0, 2000),
    kycUpdatedAt: now
  };
  await updateDoc(doc(db, 'users', linkInfo.ownerUid, 'renters', String(linkInfo.renterId)), kycPatch);
  await updateDoc(doc(db, 'renter_links', uid), {
    renterName: kycPatch.fullName,
    updatedAt: now
  });
  await setDoc(doc(db, 'users', uid), {
    renterName: kycPatch.fullName,
    renterPhone: kycPatch.mobileNumber,
    lastUpdated: now
  }, { merge: true });
}

export async function acknowledgeAgreement(ownerUid, renterId) {
  await updateDoc(doc(db, 'users', ownerUid, 'agreements', String(renterId)), {
    renterAcknowledged: true,
    acknowledgedAt: Date.now()
  });
}

export async function raiseTenantIssue(user, linkInfo, linkedRenter, form) {
  const issueId = randomDocId('issue');
  const now = Date.now();
  const payload = {
    issueId,
    ownerUid: linkInfo.ownerUid,
    renterUid: user.uid,
    renterId: Math.trunc(Number(linkInfo.renterId)),
    renterName: String(linkedRenter?.fullName || linkInfo.renterName || '').slice(0, 120),
    roomNumber: String(linkedRenter?.roomNumber || linkInfo.roomNumber || '').slice(0, 40),
    category: ['WATER', 'ELECTRICITY', 'PLUMBING', 'WIFI', 'CLEANING', 'REPAIRS', 'OTHER'].includes(form.category) ? form.category : 'OTHER',
    urgency: form.urgency === 'URGENT' ? 'URGENT' : 'NORMAL',
    title: String(form.title || '').trim().slice(0, 140),
    description: String(form.description || '').trim().slice(0, 1000),
    photoBase64: form.photoBase64 ? String(form.photoBase64).slice(0, 880000) : null,
    status: 'OPEN',
    ownerReply: '',
    createdAt: now,
    updatedAt: now,
    resolvedAt: 0
  };
  await setDoc(doc(db, 'users', linkInfo.ownerUid, 'issues', issueId), payload);
  return payload;
}

export async function cancelOpenTenantIssue(ownerUid, issueId) {
  await deleteDoc(doc(db, 'users', ownerUid, 'issues', issueId));
}

export async function submitVacateRequest(user, linkInfo, linkedRenter, { requestedMoveOutDate, reason }) {
  const requestId = randomDocId('vacate');
  const payload = {
    requestId,
    ownerUid: linkInfo.ownerUid,
    renterUid: user.uid,
    renterId: Math.trunc(Number(linkInfo.renterId)),
    renterName: String(linkedRenter?.fullName || linkInfo.renterName || '').slice(0, 120),
    roomNumber: String(linkedRenter?.roomNumber || linkInfo.roomNumber || '').slice(0, 40),
    requestedMoveOutDate: String(requestedMoveOutDate || '').trim().slice(0, 40),
    reason: String(reason || '').trim().slice(0, 500),
    pendingDueSnapshot: Number(linkedRenter?.currentDueBalance || 0),
    securityPaidSnapshot: Number(linkedRenter?.securityPaid || 0),
    status: 'PENDING',
    ownerNote: '',
    createdAt: Date.now(),
    reviewedAt: 0
  };
  await setDoc(doc(db, 'users', linkInfo.ownerUid, 'vacate_requests', requestId), payload);
  return payload;
}

export async function cancelVacateRequest(ownerUid, requestId) {
  await updateDoc(doc(db, 'users', ownerUid, 'vacate_requests', requestId), {
    status: 'CANCELLED',
    reviewedAt: Date.now()
  });
}

export async function unlinkFromProperty(uid, linkInfo) {
  if (linkInfo?.ownerUid && linkInfo?.renterId) {
    try {
      await updateDoc(doc(db, 'users', linkInfo.ownerUid, 'renters', String(linkInfo.renterId)), {
        linkStatus: 'UNLINKED',
        linkedRenterUid: null
      });
    } catch {}
  }
  await deleteDoc(doc(db, 'renter_links', uid));
}

export async function searchPublicProperties(cityQuery = '') {
  const snap = await getDocs(collection(db, 'public_properties'));
  const q = String(cityQuery || '').trim().toLowerCase();
  return snap.docs
    .map((d) => d.data())
    .filter((p) => p.isPubliclyListed && Number(p.vacantRoomsCount || 0) > 0)
    .filter((p) => {
      if (!q) return true;
      return [p.city, p.pincode, p.propertyTitle, p.addressLine, p.landmark]
        .filter(Boolean)
        .some((v) => String(v).toLowerCase().includes(q));
    })
    .sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));
}
