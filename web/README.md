# Rent Manager — Web Portal (Localhost)

This standalone `/web` folder provides the full **Owner + Renter** web application connected to the **exact same Firebase Auth & Cloud Firestore backend** (`room-rent-ddfc8`) and `firestore.rules` as the Android app. Any room, renter, bill, payment, meter reading, issue, notice, agreement, or vacate request updated on Web syncs in real time with Android (and vice versa).

## Quick Start on Localhost (Zero `npm install` needed)

### Option 1: Node.js (Recommended)
```bash
cd web
node server.mjs
```
Then open: **http://localhost:5173**

### Option 2: Python 3
```bash
cd web
python3 -m http.server 5173
```
Then open: **http://localhost:5173**

### Option 3: VS Code Live Server
Open `web/index.html` with **Live Server** (make sure the URL uses `localhost`, not `127.0.0.1` or `file://`, so Firebase Google Sign-In popup works smoothly).

## Folder Structure
- `index.html` — Single-page app entry
- `server.mjs` — Zero-dependency localhost HTTP server
- `styles/app.css` — Exact Android Light (`#CDE3EA` / `#DADDDE`) & Dark (`#0B0F19` / `#131C2E`) FinTech Emerald (`#059669`) theme
- `js/firebase/config.js` — Firebase project configuration (`room-rent-ddfc8`)
- `js/firebase/api.js` — Complete Firestore & Auth API layer matching Android `FirestoreSyncRepository` & `firestore.rules`
- `js/utils/` — Billing math, EN/HI translations, formatting, CSV export, WhatsApp-style Unseen Green Dot tracker
- `js/state/store.js` — Reactive application state
- `js/components/ui.js` — Reusable layout, navigation, drawer, badge, and modal helpers
- `js/owner/` — Owner Dashboard (2×2 interactive stat grid), Renters & Rooms, Bills, Approve (3 sub-tabs), Reports (4 sub-tabs), Issues & Notices, and all Owner modals
- `js/renter/` — Renter Home, Meter Submissions, Bills & Receipts, Notices & Support, Join by Property Code, Nearby Vacant Rooms, KYC, Agreement, and Vacate modals

## Firebase Google Sign-In Note
- `localhost` is enabled by default in Firebase Authentication. If you test on a custom LAN IP or domain later, add that domain under **Firebase Console → Authentication → Settings → Authorized domains**.
- If you register a dedicated Web App inside Firebase Console for `room-rent-ddfc8`, you can optionally update `appId` in `js/firebase/config.js` (Auth & Firestore work immediately with the existing project config).
