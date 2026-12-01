import {
  signInWithPopup,
  signOut as fbSignOut,
  onAuthStateChanged
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js';
import {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  getDocs,
  runTransaction,
  writeBatch
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';
import { auth, db, googleProvider } from './config.js';
import {
  cleanPropertyCode,
  formatPropertyCode,
  generateFormattedPropertyCode,
  isValidPropertyCode
} from '../utils/format.js';

export function watchAuth(callback) {
  return onAuthStateChanged(auth, callback);
}

export async function signInWithGoogle() {
  const result = await signInWithPopup(auth, googleProvider);
  return result.user;
}

export async function signOutUser() {
  await fbSignOut(auth);
}

export async function loadUserProfile(uid) {
  const snap = await getDoc(doc(db, 'users', uid));
  return snap.exists() ? snap.data() : null;
}

export async function registerUserRole(user, role, language = 'EN') {
  const now = Date.now();
  const base = {
    role,
    language,
    email: user.email || '',
    registeredAt: now,
    lastUpdated: now
  };
  if (role === 'OWNER') {
    base.ownerName = user.displayName || 'Property Owner';
    if (user.photoURL) base.ownerPhoto = user.photoURL;
  } else {
    base.renterName = user.displayName || 'Renter';
    if (user.photoURL) base.renterPhoto = user.photoURL;
  }
  await setDoc(doc(db, 'users', user.uid), base, { merge: true });
  return base;
}

export async function updateUserLanguage(uid, language) {
  await setDoc(doc(db, 'users', uid), { language, lastUpdated: Date.now() }, { merge: true });
}

export async function resolveOrAssignOwnerPropertyCode(uid, profile = {}) {
  const userRef = doc(db, 'users', uid);
  const userSnap = await getDoc(userRef);
  const existingData = userSnap.exists() ? userSnap.data() : {};
  const existingClean = cleanPropertyCode(existingData.propertyCode || profile.propertyCode || '');

  const ownerName = (profile.ownerName || existingData.ownerName || 'Property Owner').trim();
  const upiId = (profile.upiId ?? existingData.upiId ?? '').trim();
  const ownerPhone = (profile.ownerPhone ?? existingData.ownerPhone ?? '').trim();

  if (existingClean.length === 8 && isValidPropertyCode(existingClean)) {
    const formatted = formatPropertyCode(existingClean);
    const codeRef = doc(db, 'property_codes', existingClean);
    const codeSnap = await getDoc(codeRef);
    const codeData = codeSnap.exists() ? codeSnap.data() : null;
    if (!codeData || !codeData.active || !codeData.ownerUid || codeData.ownerUid === uid) {
      const payload = {
        ownerUid: uid,
        propertyCode: formatted,
        active: true,
        updatedAt: Date.now()
      };
      if (ownerName) payload.ownerName = ownerName;
      if (upiId) payload.upiId = upiId;
      if (ownerPhone) payload.ownerPhone = ownerPhone;
      await setDoc(codeRef, payload, { merge: true });
      return formatted;
    }
  }

  return claimUniquePropertyCode(uid, existingClean || null, { ownerName, upiId, ownerPhone });
}

export async function claimUniquePropertyCode(uid, oldCode = null, preview = {}) {
  const oldClean = cleanPropertyCode(oldCode || '');
  const now = Date.now();

  for (let attempt = 0; attempt < 8; attempt++) {
    const formatted = generateFormattedPropertyCode();
    const clean = cleanPropertyCode(formatted);
    if (clean === oldClean) continue;

    const newCodeRef = doc(db, 'property_codes', clean);
    const userRef = doc(db, 'users', uid);

    try {
      await runTransaction(db, async (tx) => {
        const snap = await tx.get(newCodeRef);
        if (snap.exists()) {
          const d = snap.data();
          if (d.active && d.ownerUid && d.ownerUid !== uid) {
            throw new Error('CODE_TAKEN');
          }
        }

        if (oldClean && oldClean.length === 8) {
          const oldRef = doc(db, 'property_codes', oldClean);
          const oldSnap = await tx.get(oldRef);
          if (oldSnap.exists() && oldSnap.data().ownerUid === uid) {
            tx.update(oldRef, {
              ownerUid: '',
              releasedByUid: uid,
              active: false,
              deactivatedAt: now,
              updatedAt: now
            });
          }
        }

        const codeDoc = {
          ownerUid: uid,
          propertyCode: formatted,
          active: true,
          updatedAt: now
        };
        if (preview.ownerName) codeDoc.ownerName = String(preview.ownerName).trim().slice(0, 120);
        if (preview.upiId !== undefined) codeDoc.upiId = String(preview.upiId).trim().slice(0, 120);
        if (preview.ownerPhone) codeDoc.ownerPhone = String(preview.ownerPhone).trim().slice(0, 30);

        tx.set(newCodeRef, codeDoc);
        tx.set(userRef, { propertyCode: formatted, lastUpdated: now }, { merge: true });
      });
      return formatted;
    } catch (err) {
      if (err.message !== 'CODE_TAKEN') throw err;
    }
  }
  throw new Error('Could not generate a unique property code. Please try again.');
}

export async function deleteAllOwnerCloudData(uid, propertyCode = '') {
  const subcollections = [
    'rooms', 'renters', 'bills', 'payments', 'expenses', 'past_renters',
    'join_requests', 'meter_submissions', 'agreements', 'issues', 'notices', 'vacate_requests'
  ];
  for (const sub of subcollections) {
    const snap = await getDocs(collection(db, 'users', uid, sub));
    if (snap.empty) continue;
    const docs = snap.docs;
    for (let i = 0; i < docs.length; i += 350) {
      const batch = writeBatch(db);
      docs.slice(i, i + 350).forEach((d) => batch.delete(d.ref));
      await batch.commit();
    }
  }
  const clean = cleanPropertyCode(propertyCode);
  if (clean.length === 8) {
    try {
      await updateDoc(doc(db, 'property_codes', clean), {
        ownerUid: '',
        releasedByUid: uid,
        active: false,
        deactivatedAt: Date.now(),
        updatedAt: Date.now()
      });
    } catch {}
  }
  try { await deleteDoc(doc(db, 'public_properties', uid)); } catch {}
  await deleteDoc(doc(db, 'users', uid));
}
