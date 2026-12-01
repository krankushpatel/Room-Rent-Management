import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js';
import {
  getAuth,
  GoogleAuthProvider,
  setPersistence,
  browserLocalPersistence
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js';
import {
  getFirestore,
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';

/**
 * Same Firebase project configured in Android (`app/google-services.json` -> room-rent-ddfc8).
 * Firebase Web API keys are public client identifiers; all access is protected by Firebase Auth
 * and Firestore Security Rules (`firestore.rules`).
 */
export const firebaseConfig = window.__FIREBASE_CONFIG__ || {
  apiKey: 'AIzaSyA8pZop0DIIp7Tc4blZqRd2J1QO-HoTqXg',
  authDomain: 'room-rent-ddfc8.firebaseapp.com',
  projectId: 'room-rent-ddfc8',
  storageBucket: 'room-rent-ddfc8.firebasestorage.app',
  messagingSenderId: '778228080361',
  appId: '1:778228080361:android:a8f194faca9d217bc29a78'
};

export const firebaseApp = initializeApp(firebaseConfig);
export const auth = getAuth(firebaseApp);

setPersistence(auth, browserLocalPersistence).catch(() => {});

export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: 'select_account' });

let firestoreInstance;
try {
  firestoreInstance = initializeFirestore(firebaseApp, {
    localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() })
  });
} catch {
  firestoreInstance = getFirestore(firebaseApp);
}

export const db = firestoreInstance;
