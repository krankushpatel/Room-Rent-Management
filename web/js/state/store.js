import { computeOwnerUnseen, computeRenterUnseen } from '../utils/unseen.js';

const listeners = new Set();

export const store = {
  authReady: false,
  user: null,
  profile: null,
  role: null, // 'OWNER' | 'RENTER' | null
  language: localStorage.getItem('rm_lang') || 'EN',
  themeMode: localStorage.getItem('rm_theme') || 'LIGHT', // 'LIGHT' | 'DARK' | 'SYSTEM'
  drawerOpen: false,

  // Owner Navigation & UI Filters
  ownerTab: 'DASHBOARD', // DASHBOARD | RENTERS | BILLS | APPROVE | REPORTS | COMMS
  ownerRentersFilter: 'ALL', // ALL | DUE | PAID | ROOMS | VACANT
  ownerRentersSearch: '',
  ownerBillsFilter: 'ALL', // ALL | UNPAID | PARTIAL | PAID
  ownerBillsSearch: '',
  ownerApproveSubTab: 0, // 0 Meter | 1 Join | 2 Vacate
  ownerReportsSubTab: 0, // 0 P&L | 1 Electricity | 2 Payments | 3 Expenses
  ownerReportsMonth: 'ALL_TIME',
  ownerCommsSubTab: 0, // 0 Issues | 1 Notices
  ownerIssueFilter: 'ALL',

  // Owner Live Firestore Data
  owner: {
    rooms: [],
    renters: [],
    bills: [],
    payments: [],
    expenses: [],
    pastRenters: [],
    joinRequests: [],
    meterSubmissions: [],
    vacateRequests: [],
    agreements: {}, // renterId -> RentAgreementDoc
    issues: [],
    notices: []
  },

  // Renter Navigation
  renterTab: 'HOME', // HOME | METER | BILLS | COMMS | NEARBY
  renterCommsSubTab: 0, // 0 Notices | 1 Issues
  nearbyResults: [],
  nearbySearched: false,
  nearbyCityQuery: '',

  // Renter Live Firestore Data
  renter: {
    linkInfo: null,
    activeJoinRequest: null,
    ownerProfile: null,
    linkedRenter: null,
    bills: [],
    payments: [],
    meterSubmissions: [],
    agreement: null,
    issues: [],
    notices: [],
    vacateRequests: []
  },

  // Active Modal Descriptor { type, payload } | null
  modal: null
};

export function subscribe(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}

export function notify() {
  listeners.forEach((fn) => fn(store));
}

export function applyTheme() {
  const mode = store.themeMode;
  let dark = mode === 'DARK';
  if (mode === 'SYSTEM') {
    dark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  }
  document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
}

export function setThemeMode(mode) {
  store.themeMode = mode;
  localStorage.setItem('rm_theme', mode);
  applyTheme();
  notify();
}

export function setLanguage(lang) {
  store.language = lang;
  localStorage.setItem('rm_lang', lang);
  notify();
}

export function getOwnerUnseen() {
  return computeOwnerUnseen(store.user?.uid, store.owner);
}

export function getRenterUnseen() {
  return computeRenterUnseen(store.user?.uid, store.renter);
}

export function showToast(message, type = 'success') {
  const root = document.getElementById('toast-root');
  if (!root) return;
  const el = document.createElement('div');
  el.className = `toast ${type === 'error' ? 'error' : ''}`;
  el.textContent = message;
  root.appendChild(el);
  setTimeout(() => el.remove(), 3400);
}
