# SmartRentManager — Pending Features & Future Improvements Roadmap

> Completed features (8-Digit Owner Code, Renter Onboarding & Owner Approval Gate, Self-Service Meter Readings & HD Photo Proof, WhatsApp UPI Reminders, Upcoming Dues Widget, Annual P&L & Vacancy Loss Analytics, Dual-Tier Google Drive Storage, UI/UX Redefinition, Owner Live GPS Location & Address Save, Nearby Vacant Room Search — Phase 2 Renter Discovery, Persistent Owner UPI ID, Rent Agreement Upload & Acknowledgement, Renter Raise Issue, and Owner Notice Board) have been removed from this list.

---

## 1. Complete "Past Stay Certificate" & Multi-Stay Archive (`past_stay_history`)

Upgrade the current basic read-only vacated view into a full **"Past Stay Certificate / History (कमरे का पिछला विवरण)"**:

1. **Room & Duration Details:**
   * Room Number (e.g., Room 102) & Property Name.
   * Period of Stay: e.g., *"15 Jan 2025 से 31 Oct 2026 (कुल 21 महीने)"*.
2. **Itemized Ledger Summary (भुगतान का पूरा ब्योरा):**
   * **Total Rent Paid** (`कुल किराया भुगतान`)
   * **Total Electricity Paid** (`कुल बिजली बिल`)
   * **Total Water Paid** (`कुल पानी का बिल`)
   * **Security Deposit Status** (`सिक्योरिटी डिपॉजिट`: Refunded / Adjusted)
   * **Dues Status Badge:** *"No Dues Pending / चुकता (All Clear)"*
3. **Owner Contact Card (मालिक का संपर्क विवरण):**
   * Landlord Name & Phone Number.
   * **1-Tap Quick Actions:** `[Call Landlord]` and `[WhatsApp Message]`.
4. **Permanent Multi-Stay Timeline:**
   * Even after an ex-tenant connects to a new room or returns to the same property later, previous stays remain permanently archived in their personal timeline.

### Firestore Schema: `past_stay_history`
Document ID: `{renterUid}_{ownerUid}_{roomNumber}`
```json
{
  "historyId": "hist_99214",
  "renterUid": "renter_uid_456",
  "renterName": "Rahul Sharma",
  "renterPhone": "+919876543210",
  "ownerUid": "firebase_uid_123",
  "ownerName": "Ankush Kumar",
  "ownerPhone": "+919876500000",
  "roomNumber": "102",
  "moveInDate": "15 Jan 2025",
  "moveOutDate": "31 Oct 2026",
  "totalMonthsStayed": 21,
  "totalRentPaid": 126000.0,
  "totalElectricityPaid": 9450.0,
  "totalWaterPaid": 2100.0,
  "securityDepositStatus": "REFUNDED",
  "securityDepositAmount": 6000.0,
  "allClearCertificate": true,
  "archivedAt": 1731055000000
}
```

---

## 2. Renter-Initiated "Vacate Room / Leave" Action

* Allow an active tenant to initiate checkout directly from the Renter Portal via a **"कमरा खाली करें (Vacate Room / Leave)"** option with confirmation.
* Triggers delinking (`linkedRenterUid = null`), marks the room Vacant/Available on the landlord side (or notifies landlord for final settlement), revokes live meter/billing write access, and generates the archived `past_stay_history` record.

---

## 3. Landlord "Reassign / Shift Room" Feature

* Allow landlords to shift an active tenant from one room to another (e.g., Room 102 -> Room 105) with a 1-tap **"Reassign Room"** action.
* Automatically updates room occupancy, moves the tenant's active portal link to the new room, and avoids requiring a new join request.

---

## 4. Renter Phone Number (OTP) Login

* Add optional **Phone Number (OTP)** authentication for tenants alongside the existing Google Sign-In flow on the login screen.

---

## 5. Auto Meter Reading OCR (Work on LAST)

* When a renter uploads or captures an electricity meter photo during self-service meter submission, run **on-device OCR (Google ML Kit Text Recognition)** to detect and extract the meter reading digits automatically.
* Auto-fill the `Current Meter Reading` field with smart validation (e.g., matching numeric patterns >= previous reading) while keeping manual edit/confirmation so renters can correct any glare/blur misreads before submitting.

---

## 6. Renter Aadhaar Verification (UIDAI / DigiLocker / Offline e-KYC — Future Phase)

* **Goal:** Verify tenant identity authentically and display a **"Verified Aadhaar"** badge on the renter profile for landlord trust and police-verification readiness.
* **Option A — 100% FREE (UIDAI Offline Paperless e-KYC / Secure QR Code Verification):**
  * **Method 1 (Aadhaar Secure QR Scan — On-Device):** Renter scans the official UIDAI Secure QR code on their e-Aadhaar / PVC Aadhaar card. App verifies UIDAI's cryptographic digital signature offline and extracts verified Name, DOB, Gender, Address, and masked Aadhaar (last 4 digits) + photo.
  * **Method 2 (UIDAI Offline e-KYC ZIP):** Renter downloads password-protected XML ZIP from `myaadhaar.uidai.gov.in` with a 4-digit Share Code and uploads it in the app → app verifies UIDAI XML signature locally, matches renter name/address, and marks **Aadhaar Verified (Offline e-KYC)**.
  * **Cost:** ₹0 (Free, no AUA/KUA license needed, works on Spark Plan).
* **Option B — DigiLocker (API Setu / MeriPehchaan OAuth):**
  * Renter logs in via official DigiLocker OAuth consent flow and shares verified e-Aadhaar XML directly with the app.
  * **Cost:** Free government API access, **but** requires registered Indian entity/business onboarding & approval on API Setu / DigiLocker (not available for individual unregistered apps).
* **Option C — Live Aadhaar OTP Verification (Licensed Third-Party KYC API):**
  * Direct UIDAI live OTP e-KYC is restricted to licensed AUA/KUA entities; private apps integrate via approved KYC providers (e.g., Cashfree Verification, Setu OKYC, Surepass, Karza, Sandbox).
  * **Cost:** **Paid** (typically ₹1.50 – ₹4.00 per successful OTP verification, requires backend Cloud Function + business KYC/GST).
* **Compliance & Privacy Rules (Aadhaar Act):**
  * Never store raw full 12-digit Aadhaar numbers or unmasked Aadhaar images in public collections; store only masked Aadhaar (`XXXX-XXXX-1234`), verification status (`VERIFIED`), verification timestamp, and hashed reference inside strictly owner/renter-scoped documents.
