export const UnseenSection = {
  OWNER_RENTERS: 'owner_renters',
  OWNER_BILLS: 'owner_bills',
  OWNER_APPROVE_METER: 'owner_approve_meter',
  OWNER_APPROVE_JOIN: 'owner_approve_join',
  OWNER_APPROVE_VACATE: 'owner_approve_vacate',
  OWNER_ISSUES: 'owner_issues',
  OWNER_NOTICES: 'owner_notices',
  OWNER_REPORTS_PNL: 'owner_reports_pnl',
  OWNER_REPORTS_ELECTRICITY: 'owner_reports_electricity',
  OWNER_REPORTS_PAYMENTS: 'owner_reports_payments',
  OWNER_REPORTS_EXPENSES: 'owner_reports_expenses',

  RENTER_METER: 'renter_meter',
  RENTER_BILLS: 'renter_bills',
  RENTER_NOTICES: 'renter_notices',
  RENTER_ISSUES: 'renter_issues',
  RENTER_AGREEMENT: 'renter_agreement'
};

const STORAGE_PREFIX = 'rm_last_seen_v1_';

export function getLastSeen(uid, sectionKey) {
  if (!uid || !sectionKey) return 0;
  try {
    return Number(localStorage.getItem(`${STORAGE_PREFIX}${uid}_${sectionKey}`) || 0);
  } catch {
    return 0;
  }
}

export function markSectionSeen(uid, sectionKey, ts = Date.now()) {
  if (!uid || !sectionKey) return;
  try {
    const prev = getLastSeen(uid, sectionKey);
    const next = Math.max(prev, Number(ts) || Date.now());
    localStorage.setItem(`${STORAGE_PREFIX}${uid}_${sectionKey}`, String(next));
  } catch {
    // ignore quota issues
  }
}

export function clearAllSeenForUser(uid) {
  if (!uid) return;
  try {
    const prefix = `${STORAGE_PREFIX}${uid}_`;
    Object.keys(localStorage).forEach((k) => {
      if (k.startsWith(prefix)) localStorage.removeItem(k);
    });
  } catch {}
}

function maxTs(items, extractor) {
  return (items || []).reduce((max, item) => {
    const v = Number(extractor(item) || 0);
    return v > max ? v : max;
  }, 0);
}

export function computeOwnerUnseen(uid, ownerState) {
  if (!uid) {
    return {
      hasUnseenRenters: false,
      hasUnseenBills: false,
      hasUnseenMeterSubs: false,
      hasUnseenJoinReqs: false,
      hasUnseenVacateReqs: false,
      hasUnseenApprove: false,
      hasUnseenIssues: false,
      hasUnseenNotices: false,
      hasUnseenDashboard: false,
      hasUnseenComms: false,
      hasUnseenPnl: false,
      hasUnseenElectricity: false,
      hasUnseenPayments: false,
      hasUnseenExpenses: false,
      hasUnseenReports: false
    };
  }

  const latestRenter = maxTs(ownerState.renters, (r) => r.kycUpdatedAt || r.id || 0);
  const latestBill = maxTs(ownerState.bills, (b) => b.createdDate || 0);
  const latestPayment = maxTs(ownerState.payments, (p) => p.paymentDate || 0);
  const latestExpense = maxTs(ownerState.expenses, (e) => e.dateMs || 0);
  const latestMeter = maxTs(
    (ownerState.meterSubmissions || []).filter((m) => m.status === 'PENDING' || m.status === 'PROCESSING'),
    (m) => m.createdAt || 0
  );
  const latestJoin = maxTs(
    (ownerState.joinRequests || []).filter((j) => j.status === 'PENDING'),
    (j) => j.createdAt || 0
  );
  const latestVacate = maxTs(
    (ownerState.vacateRequests || []).filter((v) => v.status === 'PENDING'),
    (v) => v.createdAt || 0
  );
  const latestIssue = maxTs(ownerState.issues, (i) => i.updatedAt || i.createdAt || 0);
  const latestNotice = maxTs(ownerState.notices, (n) => n.createdAt || 0);
  const latestElecBill = maxTs(
    (ownerState.bills || []).filter((b) => Number(b.electricityUnits || 0) > 0 || Number(b.electricityCost || 0) > 0),
    (b) => b.createdDate || 0
  );
  const latestPnl = Math.max(latestPayment, latestExpense, latestBill);

  const hasUnseenRenters = latestRenter > getLastSeen(uid, UnseenSection.OWNER_RENTERS);
  const hasUnseenBills = Math.max(latestBill, latestPayment) > getLastSeen(uid, UnseenSection.OWNER_BILLS);
  const hasUnseenMeterSubs = latestMeter > getLastSeen(uid, UnseenSection.OWNER_APPROVE_METER);
  const hasUnseenJoinReqs = latestJoin > getLastSeen(uid, UnseenSection.OWNER_APPROVE_JOIN);
  const hasUnseenVacateReqs = latestVacate > getLastSeen(uid, UnseenSection.OWNER_APPROVE_VACATE);
  const hasUnseenIssues = latestIssue > getLastSeen(uid, UnseenSection.OWNER_ISSUES);
  const hasUnseenNotices = latestNotice > getLastSeen(uid, UnseenSection.OWNER_NOTICES);
  const hasUnseenPnl = latestPnl > getLastSeen(uid, UnseenSection.OWNER_REPORTS_PNL);
  const hasUnseenElectricity = latestElecBill > getLastSeen(uid, UnseenSection.OWNER_REPORTS_ELECTRICITY);
  const hasUnseenPayments = latestPayment > getLastSeen(uid, UnseenSection.OWNER_REPORTS_PAYMENTS);
  const hasUnseenExpenses = latestExpense > getLastSeen(uid, UnseenSection.OWNER_REPORTS_EXPENSES);

  return {
    hasUnseenRenters,
    hasUnseenBills,
    hasUnseenMeterSubs,
    hasUnseenJoinReqs,
    hasUnseenVacateReqs,
    hasUnseenApprove: hasUnseenMeterSubs || hasUnseenJoinReqs || hasUnseenVacateReqs,
    hasUnseenIssues,
    hasUnseenNotices,
    hasUnseenDashboard: hasUnseenIssues || hasUnseenNotices,
    hasUnseenComms: hasUnseenIssues || hasUnseenNotices,
    hasUnseenPnl,
    hasUnseenElectricity,
    hasUnseenPayments,
    hasUnseenExpenses,
    hasUnseenReports: hasUnseenPnl || hasUnseenElectricity || hasUnseenPayments || hasUnseenExpenses
  };
}

export function computeRenterUnseen(uid, portal) {
  if (!uid) {
    return {
      hasUnseenMeter: false,
      hasUnseenBills: false,
      hasUnseenNotices: false,
      hasUnseenIssues: false,
      hasUnseenAgreement: false,
      hasUnseenHome: false
    };
  }

  const latestMeter = maxTs(portal.meterSubmissions, (m) => m.reviewedAt || m.createdAt || 0);
  const latestBill = maxTs(portal.bills, (b) => b.createdDate || 0);
  const latestPay = maxTs(portal.payments, (p) => p.paymentDate || 0);
  const latestNotice = maxTs(portal.notices, (n) => n.createdAt || 0);
  const latestIssue = maxTs(portal.issues, (i) => i.updatedAt || i.createdAt || 0);
  const latestAgreement = Number(portal.agreement?.updatedAt || portal.agreement?.uploadedAt || 0);

  const hasUnseenMeter = latestMeter > getLastSeen(uid, UnseenSection.RENTER_METER);
  const hasUnseenBills = Math.max(latestBill, latestPay) > getLastSeen(uid, UnseenSection.RENTER_BILLS);
  const hasUnseenNotices = latestNotice > getLastSeen(uid, UnseenSection.RENTER_NOTICES);
  const hasUnseenIssues = latestIssue > getLastSeen(uid, UnseenSection.RENTER_ISSUES);
  const hasUnseenAgreement = latestAgreement > getLastSeen(uid, UnseenSection.RENTER_AGREEMENT);

  return {
    hasUnseenMeter,
    hasUnseenBills,
    hasUnseenNotices,
    hasUnseenIssues,
    hasUnseenAgreement,
    hasUnseenHome: hasUnseenNotices || hasUnseenIssues || hasUnseenAgreement
  };
}
