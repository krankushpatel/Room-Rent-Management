import {
  store,
  subscribe,
  notify,
  applyTheme,
  setThemeMode,
  setLanguage,
  getOwnerUnseen,
  getRenterUnseen,
  showToast
} from './state/store.js';
import {
  watchAuth,
  signInWithGoogle,
  signOutUser,
  loadUserProfile,
  registerUserRole,
  updateUserLanguage,
  resolveOrAssignOwnerPropertyCode,
  claimUniquePropertyCode,
  deleteAllOwnerCloudData
} from './firebase/authApi.js';
import {
  startOwnerSync,
  stopOwnerSync,
  saveOwnerProfile,
  saveOwnerPropertyLocationAndListing,
  saveRoom,
  deleteRoom,
  saveRenter,
  archiveAndRemoveRenter,
  deletePastRenter,
  generateBill,
  recordOwnerPayment,
  deleteBill,
  addExpense,
  deleteExpense,
  approveJoinRequest,
  rejectJoinRequest,
  approveMeterSubmission,
  rejectMeterSubmission,
  reviewVacateRequest,
  saveRentAgreement,
  deleteRentAgreement,
  updateTenantIssue,
  sendOwnerNotice,
  deleteOwnerNotice
} from './firebase/ownerApi.js';
import {
  startRenterSync,
  stopRenterSync,
  lookupOwnerByPropertyCode,
  submitJoinRequest,
  cancelJoinRequest,
  submitRenterMeterReading,
  recordRenterSelfPayment,
  updateRenterKycProfile,
  acknowledgeAgreement,
  raiseTenantIssue,
  cancelOpenTenantIssue,
  submitVacateRequest,
  cancelVacateRequest,
  unlinkFromProperty,
  searchPublicProperties
} from './firebase/renterApi.js';
import { renderAuthScreen, renderRolePicker } from './components/ui.js';
import { renderOwnerShell, renderRenterShell } from './layout.js';
import { renderOwnerModal } from './owner/modals.js';
import { renderRenterModal } from './renter/modals.js';
import { UnseenSection, markSectionSeen, clearAllSeenForUser } from './utils/unseen.js';
import {
  downloadCsv,
  printReceipt,
  compressImageToDataUrl,
  readFileAsBase64,
  openBase64Pdf
} from './utils/format.js';

const appEl = document.getElementById('app');
const modalRoot = document.getElementById('modal-root');

function markActiveViewSeen() {
  const uid = store.user?.uid;
  if (!uid) return;

  if (store.role === 'OWNER') {
    if (store.ownerTab === 'RENTERS') markSectionSeen(uid, UnseenSection.OWNER_RENTERS);
    else if (store.ownerTab === 'BILLS') markSectionSeen(uid, UnseenSection.OWNER_BILLS);
    else if (store.ownerTab === 'APPROVE') {
      const map = [UnseenSection.OWNER_APPROVE_METER, UnseenSection.OWNER_APPROVE_JOIN, UnseenSection.OWNER_APPROVE_VACATE];
      markSectionSeen(uid, map[store.ownerApproveSubTab] || UnseenSection.OWNER_APPROVE_METER);
    } else if (store.ownerTab === 'REPORTS') {
      const map = [UnseenSection.OWNER_REPORTS_PNL, UnseenSection.OWNER_REPORTS_ELECTRICITY, UnseenSection.OWNER_REPORTS_PAYMENTS, UnseenSection.OWNER_REPORTS_EXPENSES];
      markSectionSeen(uid, map[store.ownerReportsSubTab] || UnseenSection.OWNER_REPORTS_PNL);
    } else if (store.ownerTab === 'COMMS') {
      markSectionSeen(uid, store.ownerCommsSubTab === 0 ? UnseenSection.OWNER_ISSUES : UnseenSection.OWNER_NOTICES);
    }
  } else if (store.role === 'RENTER') {
    if (store.renterTab === 'METER') markSectionSeen(uid, UnseenSection.RENTER_METER);
    else if (store.renterTab === 'BILLS') markSectionSeen(uid, UnseenSection.RENTER_BILLS);
    else if (store.renterTab === 'COMMS') {
      markSectionSeen(uid, store.renterCommsSubTab === 0 ? UnseenSection.RENTER_NOTICES : UnseenSection.RENTER_ISSUES);
    }
    if (store.modal?.type === 'renter-agreement') {
      markSectionSeen(uid, UnseenSection.RENTER_AGREEMENT);
    }
  }
}

function render() {
  // Preserve search input focus/cursor if user is actively typing
  const activeEl = document.activeElement;
  const activeId = activeEl?.id || '';
  const selStart = activeEl?.selectionStart ?? null;

  if (!store.authReady) {
    appEl.innerHTML = `<div class="boot-loader"><div class="boot-spinner"></div><p>Connecting to Firebase...</p></div>`;
    modalRoot.innerHTML = '';
    return;
  }

  if (!store.user) {
    appEl.innerHTML = renderAuthScreen(store.language);
    modalRoot.innerHTML = '';
    return;
  }

  if (!store.role) {
    appEl.innerHTML = renderRolePicker(store.user, store.language);
    modalRoot.innerHTML = '';
    return;
  }

  markActiveViewSeen();

  if (store.role === 'OWNER') {
    appEl.innerHTML = renderOwnerShell(store, getOwnerUnseen());
    modalRoot.innerHTML = renderOwnerModal(store);
  } else {
    appEl.innerHTML = renderRenterShell(store, getRenterUnseen());
    modalRoot.innerHTML = renderRenterModal(store);
  }

  if (activeId === 'owner-renters-search' || activeId === 'owner-bills-search') {
    const restored = document.getElementById(activeId);
    if (restored) {
      restored.focus();
      if (selStart !== null) restored.setSelectionRange(selStart, selStart);
    }
  }
}

subscribe(render);
applyTheme();

// ==================== AUTH BOOTSTRAP ====================

watchAuth(async (user) => {
  stopOwnerSync();
  stopRenterSync();
  store.user = user;
  store.profile = null;
  store.role = null;
  store.modal = null;

  if (!user) {
    store.authReady = true;
    notify();
    return;
  }

  try {
    const profile = await loadUserProfile(user.uid);
    store.profile = profile;
    if (profile?.language === 'HI' || profile?.language === 'EN') {
      setLanguage(profile.language);
    }
    if (profile?.role === 'OWNER' || profile?.role === 'RENTER') {
      store.role = profile.role;
      startRoleSync(user.uid, profile.role, profile);
    }
  } catch (err) {
    showToast(`Failed to load account: ${err.message}`, 'error');
  } finally {
    store.authReady = true;
    notify();
  }
});

async function startRoleSync(uid, role, profile) {
  if (role === 'OWNER') {
    startOwnerSync(uid, store, notify);
    try {
      const code = await resolveOrAssignOwnerPropertyCode(uid, profile || {});
      store.profile = { ...(store.profile || {}), propertyCode: code };
      notify();
    } catch {}
  } else {
    startRenterSync(uid, store, notify);
  }
}

// ==================== CLICK ACTIONS ====================

document.addEventListener('click', async (ev) => {
  const target = ev.target.closest('[data-action]');
  if (!target) return;

  const action = target.dataset.action;
  if (action === 'close-modal-backdrop' && ev.target !== target) return;

  try {
    switch (action) {
      case 'google-signin':
        await signInWithGoogle();
        break;

      case 'choose-role': {
        const chosen = target.dataset.role;
        const prof = await registerUserRole(store.user, chosen, store.language);
        store.profile = prof;
        store.role = chosen;
        await startRoleSync(store.user.uid, chosen, prof);
        showToast(`Signed in as ${chosen === 'OWNER' ? 'Property Owner' : 'Tenant / Renter'}`);
        notify();
        break;
      }

      case 'sign-out':
        stopOwnerSync();
        stopRenterSync();
        await signOutUser();
        showToast('Signed out');
        break;

      case 'toggle-drawer':
        store.drawerOpen = !store.drawerOpen;
        notify();
        break;

      case 'close-drawer':
        store.drawerOpen = false;
        notify();
        break;

      case 'set-theme':
        setThemeMode(target.dataset.themeMode);
        break;

      case 'toggle-lang': {
        const nextLang = store.language === 'EN' ? 'HI' : 'EN';
        setLanguage(nextLang);
        if (store.user) updateUserLanguage(store.user.uid, nextLang).catch(() => {});
        break;
      }

      case 'set-lang': {
        const nextLang = target.dataset.lang;
        setLanguage(nextLang);
        if (store.user) updateUserLanguage(store.user.uid, nextLang).catch(() => {});
        break;
      }

      case 'nav-owner':
        store.ownerTab = target.dataset.tab;
        store.drawerOpen = false;
        notify();
        break;

      case 'dash-stat-nav':
        store.ownerRentersFilter = target.dataset.filter || 'ALL';
        store.ownerTab = 'RENTERS';
        notify();
        break;

      case 'open-owner-comms':
        store.ownerCommsSubTab = Number(target.dataset.subtab || 0);
        store.ownerTab = 'COMMS';
        store.drawerOpen = false;
        notify();
        break;

      case 'set-renters-filter':
        store.ownerRentersFilter = target.dataset.filter;
        notify();
        break;

      case 'clear-renters-search':
        store.ownerRentersSearch = '';
        notify();
        break;

      case 'set-bills-filter':
        store.ownerBillsFilter = target.dataset.filter;
        notify();
        break;

      case 'set-approve-subtab':
        store.ownerApproveSubTab = Number(target.dataset.subtab);
        notify();
        break;

      case 'set-reports-subtab':
        store.ownerReportsSubTab = Number(target.dataset.subtab);
        notify();
        break;

      case 'set-owner-comms-subtab':
        store.ownerCommsSubTab = Number(target.dataset.subtab);
        notify();
        break;

      case 'set-owner-issue-filter':
        store.ownerIssueFilter = target.dataset.filter;
        notify();
        break;

      case 'nav-renter':
        store.renterTab = target.dataset.tab;
        store.drawerOpen = false;
        notify();
        break;

      case 'open-renter-comms':
        store.renterCommsSubTab = Number(target.dataset.subtab || 0);
        store.renterTab = 'COMMS';
        store.drawerOpen = false;
        notify();
        break;

      case 'set-renter-comms-subtab':
        store.renterCommsSubTab = Number(target.dataset.subtab);
        notify();
        break;

      case 'open-modal':
        store.drawerOpen = false;
        store.modal = {
          type: target.dataset.modal,
          payload: { id: target.dataset.id, room: target.dataset.room, billId: target.dataset.billId }
        };
        notify();
        break;

      case 'close-modal':
      case 'close-modal-backdrop':
        store.modal = null;
        notify();
        break;

      case 'delete-room':
        if (confirm('Delete this room?')) {
          await deleteRoom(store.user.uid, target.dataset.id);
          showToast('Room deleted');
        }
        break;

      case 'delete-bill': {
        const bill = store.owner.bills.find((b) => String(b.id) === String(target.dataset.id));
        if (bill && confirm(`Delete bill for ${bill.billMonthYear}?`)) {
          const renter = store.owner.renters.find((r) => Number(r.id) === Number(bill.renterId));
          await deleteBill(store.user.uid, bill, renter);
          showToast('Bill deleted');
        }
        break;
      }

      case 'delete-expense':
        if (confirm('Delete this expense?')) {
          await deleteExpense(store.user.uid, target.dataset.id);
          showToast('Expense removed');
        }
        break;

      case 'archive-renter': {
        const renter = store.owner.renters.find((r) => String(r.id) === String(target.dataset.id));
        if (renter && confirm(`Checkout ${renter.fullName} and move to Past Tenants?`)) {
          const totalPaid = store.owner.payments
            .filter((p) => Number(p.renterId) === Number(renter.id))
            .reduce((s, p) => s + Number(p.amountPaid || 0), 0);
          await archiveAndRemoveRenter(store.user.uid, renter, {
            rooms: store.owner.rooms,
            pastRenters: store.owner.pastRenters,
            totalPaid
          });
          store.modal = null;
          showToast('Tenant checked out & archived');
          notify();
        }
        break;
      }

      case 'delete-past-renter':
        if (confirm('Remove this past tenant record?')) {
          await deletePastRenter(store.user.uid, target.dataset.id);
          showToast('Past tenant removed');
        }
        break;

      case 'approve-meter': {
        const sub = store.owner.meterSubmissions.find((m) => m.submissionId === target.dataset.id);
        const renter = store.owner.renters.find((r) => Number(r.id) === Number(sub?.renterId));
        if (!sub || !renter) throw new Error('Matching renter not found');
        await approveMeterSubmission(store.user.uid, sub, renter, store.owner.bills);
        showToast('Meter reading approved & bill generated!');
        break;
      }

      case 'reject-meter': {
        const reason = prompt('Reason for rejecting meter submission:', 'Meter photo/reading unclear');
        if (reason !== null) {
          await rejectMeterSubmission(store.user.uid, target.dataset.id, reason);
          showToast('Meter submission rejected');
        }
        break;
      }

      case 'reject-join': {
        const reason = prompt('Reason for rejecting join request:', 'Room unavailable');
        if (reason !== null) {
          await rejectJoinRequest(store.user.uid, target.dataset.id, reason);
          showToast('Join request rejected');
        }
        break;
      }

      case 'approve-vacate': {
        const req = store.owner.vacateRequests.find((v) => v.requestId === target.dataset.id);
        if (req && confirm(`Approve vacate notice for ${req.renterName} (Room ${req.roomNumber}) and archive tenant?`)) {
          const renter = store.owner.renters.find((r) => Number(r.id) === Number(req.renterId));
          const totalPaid = store.owner.payments
            .filter((p) => Number(p.renterId) === Number(req.renterId))
            .reduce((s, p) => s + Number(p.amountPaid || 0), 0);
          await reviewVacateRequest(store.user.uid, req, true, 'Checkout approved via Web', {
            renter,
            rooms: store.owner.rooms,
            pastRenters: store.owner.pastRenters,
            totalPaid
          });
          showToast('Vacate approved & room marked vacant');
        }
        break;
      }

      case 'decline-vacate': {
        const req = store.owner.vacateRequests.find((v) => v.requestId === target.dataset.id);
        const note = req ? prompt('Note for declining vacate request:', 'Please clear pending dues first') : null;
        if (req && note !== null) {
          await reviewVacateRequest(store.user.uid, req, false, note);
          showToast('Vacate request declined');
        }
        break;
      }

      case 'delete-notice':
        if (confirm('Delete this notice?')) {
          await deleteOwnerNotice(store.user.uid, target.dataset.id);
          showToast('Notice deleted');
        }
        break;

      case 'view-agreement-pdf': {
        const ag = store.owner.agreements[Number(target.dataset.renterId)];
        if (ag?.pdfBase64) openBase64Pdf(ag.pdfBase64, ag.fileName);
        else showToast('PDF data not found', 'error');
        break;
      }

      case 'delete-agreement':
        if (confirm('Delete this rent agreement?')) {
          await deleteRentAgreement(store.user.uid, target.dataset.renterId);
          showToast('Agreement deleted');
        }
        break;

      case 'copy-property-code':
        if (store.profile?.propertyCode) {
          await navigator.clipboard.writeText(store.profile.propertyCode);
          showToast(`Copied ${store.profile.propertyCode}`);
        }
        break;

      case 'regenerate-property-code':
        if (confirm('Generate a new unique Property Code? Your old code will be deactivated.')) {
          const code = await claimUniquePropertyCode(store.user.uid, store.profile?.propertyCode, {
            ownerName: store.profile?.ownerName,
            upiId: store.profile?.upiId,
            ownerPhone: store.profile?.ownerPhone
          });
          store.profile = { ...(store.profile || {}), propertyCode: code };
          showToast(`New Property Code: ${code}`);
          notify();
        }
        break;

      case 'export-csv': {
        const kind = target.dataset.kind;
        if (kind === 'renters') {
          downloadCsv('renters.csv', ['ID', 'Name', 'Room', 'Mobile', 'Monthly Rent', 'Due Balance', 'Security Paid'],
            store.owner.renters.map((r) => [r.id, r.fullName, r.roomNumber, r.mobileNumber, r.monthlyRent, r.currentDueBalance, r.securityPaid]));
        } else if (kind === 'bills') {
          downloadCsv('bills.csv', ['ID', 'Month', 'Tenant', 'Room', 'Rent', 'Elec Units', 'Elec Cost', 'Water', 'Total', 'Paid', 'Status'],
            store.owner.bills.map((b) => [b.id, b.billMonthYear, b.renterName, b.roomNumber, b.rentAmount, b.electricityUnits, b.electricityCost, b.waterCharge, b.totalBillAmount, b.paidAmount, b.status]));
        } else if (kind === 'payments') {
          downloadCsv('payments.csv', ['ID', 'Date', 'Tenant', 'Room', 'Mode', 'Amount', 'Ref', 'Remarks'],
            store.owner.payments.map((p) => [p.id, p.paymentDateFormatted, p.renterName, p.roomNumber, p.paymentMode, p.amountPaid, p.transactionRef, p.remarks]));
        } else if (kind === 'expenses') {
          downloadCsv('expenses.csv', ['ID', 'Date', 'Category', 'Amount', 'Notes'],
            store.owner.expenses.map((e) => [e.id, e.dateFormatted, e.category, e.amount, e.notes]));
        }
        showToast('CSV exported!');
        break;
      }

      case 'print-payment': {
        const p = store.owner.payments.find((x) => String(x.id) === String(target.dataset.id));
        if (p) printReceipt({ ...p, landlordName: store.profile?.ownerName || store.user?.displayName });
        break;
      }

      case 'print-renter-payment': {
        const p = store.renter.payments.find((x) => String(x.id) === String(target.dataset.id));
        if (p) printReceipt({ ...p, landlordName: store.renter.ownerProfile?.ownerName || store.renter.linkInfo?.ownerName });
        break;
      }

      case 'delete-account-data':
        if (confirm('WARNING: Permanently delete ALL cloud data for this owner account?')) {
          await deleteAllOwnerCloudData(store.user.uid, store.profile?.propertyCode || '');
          clearAllSeenForUser(store.user.uid);
          store.modal = null;
          await signOutUser();
          showToast('Cloud account data deleted');
        }
        break;

      case 'cancel-join-request': {
        const req = store.renter.activeJoinRequest;
        if (req && confirm('Cancel your pending join request?')) {
          await cancelJoinRequest(store.user.uid, req.ownerUid, req.requestId);
          showToast('Join request cancelled');
        }
        break;
      }

      case 'open-renter-agreement-pdf':
        if (store.renter.agreement?.pdfBase64) {
          openBase64Pdf(store.renter.agreement.pdfBase64, store.renter.agreement.fileName);
        }
        break;

      case 'acknowledge-agreement':
        await acknowledgeAgreement(store.renter.linkInfo.ownerUid, store.renter.linkInfo.renterId);
        showToast('Rent Agreement acknowledged ✓');
        break;

      case 'cancel-renter-issue':
        if (confirm('Cancel this open issue?')) {
          await cancelOpenTenantIssue(store.renter.linkInfo.ownerUid, target.dataset.id);
          showToast('Issue cancelled');
        }
        break;

      case 'cancel-vacate':
        if (confirm('Cancel your vacate notice?')) {
          await cancelVacateRequest(store.renter.linkInfo.ownerUid, target.dataset.id);
          showToast('Vacate notice cancelled');
        }
        break;

      case 'unlink-property':
        if (confirm('Unlink from your current property? You can join another property using a code later.')) {
          await unlinkFromProperty(store.user.uid, store.renter.linkInfo);
          store.renterTab = 'HOME';
          showToast('Unlinked from property');
          notify();
        }
        break;
    }
  } catch (err) {
    console.error(err);
    showToast(err?.message || 'Action failed', 'error');
  }
});

// ==================== LIVE SEARCH INPUTS ====================

document.addEventListener('input', (ev) => {
  if (ev.target.id === 'owner-renters-search') {
    store.ownerRentersSearch = ev.target.value;
    notify();
  } else if (ev.target.id === 'owner-bills-search') {
    store.ownerBillsSearch = ev.target.value;
    notify();
  }
});

// Auto-fill Generate Bill modal fields when switching tenant dropdown
document.addEventListener('change', (ev) => {
  if (ev.target.id === 'bill-renter-select') {
    const r = store.owner.renters.find((x) => String(x.id) === String(ev.target.value));
    const form = document.getElementById('form-bill');
    if (r && form) {
      form.rentAmount.value = Number(r.monthlyRent || 0);
      form.previousElectricityMeter.value = Number(r.initialElectricityMeter || 0);
      form.currentElectricityMeter.value = Number(r.initialElectricityMeter || 0);
      form.unitRate.value = Number(r.electricityUnitRate || 10);
      form.waterCharge.value = Number(r.fixedWaterCharge || 0);
    }
  }
});

// ==================== FORM SUBMISSIONS ====================

document.addEventListener('submit', async (ev) => {
  const form = ev.target;
  if (!form.id) return;
  ev.preventDefault();

  const fd = new FormData(form);
  const data = Object.fromEntries(fd.entries());

  try {
    switch (form.id) {
      case 'form-room': {
        await saveRoom(store.user.uid, {
          id: form.dataset.editId ? Number(form.dataset.editId) : 0,
          roomNumber: data.roomNumber,
          floor: data.floor,
          defaultMonthlyRent: Number(data.defaultMonthlyRent),
          defaultWaterBill: Number(data.defaultWaterBill),
          electricityUnitRate: Number(data.electricityUnitRate),
          isOccupied: data.isOccupied === 'true'
        }, store.owner.rooms);
        store.modal = null;
        showToast('Room saved!');
        notify();
        break;
      }

      case 'form-renter': {
        const editId = form.dataset.editId ? Number(form.dataset.editId) : 0;
        const prev = editId ? store.owner.renters.find((r) => Number(r.id) === editId) : {};
        await saveRenter(store.user.uid, { ...prev, ...data, id: editId }, store.owner.renters, store.owner.rooms);
        store.modal = null;
        showToast(editId ? 'Renter updated!' : 'Renter added!');
        notify();
        break;
      }

      case 'form-bill': {
        const renter = store.owner.renters.find((r) => String(r.id) === String(data.renterId));
        if (!renter) throw new Error('Select a valid tenant');
        await generateBill(store.user.uid, renter, data, store.owner.bills);
        store.modal = null;
        showToast('Monthly bill generated!');
        notify();
        break;
      }

      case 'form-collect-payment': {
        const renter = store.owner.renters.find((r) => String(r.id) === String(form.dataset.renterId));
        if (!renter) throw new Error('Renter not found');
        const bill = data.billId ? store.owner.bills.find((b) => String(b.id) === String(data.billId)) : null;
        await recordOwnerPayment(store.user.uid, renter, {
          amountPaid: Number(data.amountPaid),
          paymentMode: data.paymentMode,
          bill,
          transactionRef: data.transactionRef,
          remarks: data.remarks
        }, store.owner.payments);
        store.modal = null;
        showToast('Payment recorded!');
        notify();
        break;
      }

      case 'form-upload-agreement': {
        const renter = store.owner.renters.find((r) => String(r.id) === String(form.dataset.renterId));
        const file = form.pdfFile?.files?.[0];
        if (!renter || !file) throw new Error('Select a PDF file');
        if (file.size > 620000) throw new Error('Please choose a compact PDF under 600 KB for Firestore sync');
        const base64 = await readFileAsBase64(file);
        await saveRentAgreement(store.user.uid, renter, {
          fileName: file.name,
          pdfBase64: base64,
          fileSizeBytes: file.size,
          startDate: data.startDate,
          endDate: data.endDate
        });
        showToast('Rent Agreement uploaded & synced!');
        break;
      }

      case 'form-approve-join': {
        const req = store.owner.joinRequests.find((j) => j.requestId === form.dataset.requestId);
        if (!req) throw new Error('Join request not found');
        await approveJoinRequest(store.user.uid, req, {
          roomNumber: data.roomNumber,
          monthlyRent: Number(data.monthlyRent),
          existingRenterId: data.existingRenterId ? Number(data.existingRenterId) : null,
          ownerName: store.profile?.ownerName || store.user?.displayName,
          existingRenters: store.owner.renters,
          rooms: store.owner.rooms
        });
        store.modal = null;
        showToast('Tenant approved & linked!');
        notify();
        break;
      }

      case 'form-expense': {
        await addExpense(store.user.uid, data, store.owner.expenses);
        store.modal = null;
        showToast('Expense added!');
        notify();
        break;
      }

      case 'form-reply-issue': {
        await updateTenantIssue(store.user.uid, form.dataset.issueId, data.status, data.ownerReply);
        store.modal = null;
        showToast('Issue status updated!');
        notify();
        break;
      }

      case 'form-notice': {
        const isPersonal = data.targetRenterId && data.targetRenterId !== 'ALL';
        const targetRenter = isPersonal ? store.owner.renters.find((r) => String(r.id) === String(data.targetRenterId)) : null;
        await sendOwnerNotice(store.user.uid, {
          ownerName: store.profile?.ownerName || store.user?.displayName,
          title: data.title,
          message: data.message,
          priority: data.priority,
          targetType: isPersonal ? 'PERSONAL' : 'ALL',
          targetRenter
        });
        store.modal = null;
        showToast('Notice published to tenants!');
        notify();
        break;
      }

      case 'form-owner-profile': {
        await saveOwnerProfile(store.user.uid, {
          ...data,
          propertyCode: store.profile?.propertyCode || ''
        });
        store.modal = null;
        showToast('Profile & UPI saved!');
        notify();
        break;
      }

      case 'form-property-info': {
        await saveOwnerPropertyLocationAndListing(
          store.user.uid,
          {
            ...data,
            isPubliclyListed: data.isPubliclyListed === 'true',
            allowPublicContact: data.allowPublicContact === 'true'
          },
          store.owner.rooms,
          store.profile?.ownerName || store.user?.displayName || 'Owner'
        );
        store.modal = null;
        showToast('Property info updated!');
        notify();
        break;
      }

      case 'form-lookup-code': {
        const preview = await lookupOwnerByPropertyCode(data.propertyCode);
        store.modal = { type: 'join-property-confirm', payload: preview };
        notify();
        break;
      }

      case 'form-submit-join': {
        await submitJoinRequest(store.user, store.modal.payload, data);
        store.modal = null;
        showToast('Join request sent to owner!');
        notify();
        break;
      }

      case 'form-renter-meter': {
        const file = form.meterPhoto?.files?.[0];
        let photoBase64 = null;
        if (file) {
          photoBase64 = await compressImageToDataUrl(file, 900, 0.7);
        }
        await submitRenterMeterReading(store.user, store.renter.linkInfo, store.renter.linkedRenter, {
          ...data,
          meterPhotoBase64: photoBase64
        });
        form.reset();
        showToast('Meter reading submitted for owner approval!');
        break;
      }

      case 'form-renter-pay': {
        const bill = data.billId ? store.renter.bills.find((b) => String(b.id) === String(data.billId)) : null;
        await recordRenterSelfPayment(
          store.user,
          store.renter.linkInfo,
          store.renter.linkedRenter,
          {
            amountPaid: Number(data.amountPaid),
            paymentMode: data.paymentMode,
            bill,
            transactionRef: data.transactionRef,
            remarks: data.remarks
          },
          store.renter.payments
        );
        store.modal = null;
        showToast('Payment recorded & synced!');
        notify();
        break;
      }

      case 'form-renter-kyc': {
        await updateRenterKycProfile(store.user.uid, store.renter.linkInfo, data);
        store.modal = null;
        showToast('KYC profile updated!');
        notify();
        break;
      }

      case 'form-renter-issue': {
        const file = form.issuePhoto?.files?.[0];
        let photoBase64 = null;
        if (file) photoBase64 = await compressImageToDataUrl(file, 900, 0.7);
        await raiseTenantIssue(store.user, store.renter.linkInfo, store.renter.linkedRenter, {
          ...data,
          photoBase64
        });
        store.modal = null;
        showToast('Maintenance issue submitted!');
        notify();
        break;
      }

      case 'form-renter-vacate': {
        await submitVacateRequest(store.user, store.renter.linkInfo, store.renter.linkedRenter, data);
        store.modal = null;
        showToast('Vacate notice sent to owner!');
        notify();
        break;
      }

      case 'form-search-nearby': {
        store.nearbyCityQuery = data.city || '';
        store.nearbyResults = await searchPublicProperties(store.nearbyCityQuery);
        store.nearbySearched = true;
        notify();
        break;
      }
    }
  } catch (err) {
    console.error(err);
    showToast(err?.message || 'Operation failed', 'error');
  }
});

// Close modal or drawer on Escape key
document.addEventListener('keydown', (ev) => {
  if (ev.key === 'Escape') {
    if (store.modal) {
      store.modal = null;
      notify();
    } else if (store.drawerOpen) {
      store.drawerOpen = false;
      notify();
    }
  }
});
