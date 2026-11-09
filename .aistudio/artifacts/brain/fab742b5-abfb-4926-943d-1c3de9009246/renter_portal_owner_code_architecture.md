# 🏢 SmartRentManager — 8-Digit Owner Code & Renter Self-Service Portal Architecture

## 1. Executive Summary & Concept Validation

The user's vision introduces an enterprise-grade, **Zero-Trust Multi-Tenant Architecture** tailored for residential rental management in India.

### Key Strengths of the User's Idea:
1. **Verified Renter Identity:** Renters log in using **Phone Number (OTP) or Google Sign-In**, establishing true digital identity rather than anonymous entry.
2. **8-Digit Numerical Property Code:** Simple, human-friendly identifier (e.g., `8492-3105`) that is easy to share via WhatsApp or write on the building's notice board.
3. **Dynamic Code Rotation:** Owners can reset/change their 8-digit code anytime with 1-tap, instantly invalidating old codes when tenants move out.
4. **Owner Approval Gate (Zero-Leak Security):** Even if an unauthorized stranger discovers the 8-digit code, they **cannot view any rent, tenant info, or room records**. They are placed in a **"Pending Join Request"** queue. Only when the landlord explicitly clicks **"Approve & Assign Room"** does the tenant gain access to their assigned room.
5. **Self-Service Sub-Meter Billing:** Renters photograph their own room sub-meter, enter the reading, and generate the bill. The photo saves directly to the **Owner's Personal Google Drive** (`SmartRentManager/Meter_Readings`) at **₹0 server cost**, eliminating month-end landlord friction and billing disputes.
6. **Dual-Billing Engine:** Either the owner or the renter can generate the monthly bill, with mutual verification and duplicate prevention.
7. **Clean Delinking & Read-Only Stay History:** When a tenant leaves, their room link is severed immediately. However, the tenant keeps a permanent read-only stay ledger (duration, total rent/electricity/water paid) and landlord contact card with 1-tap call/WhatsApp buttons for future reference or re-renting.

---

## 2. System Architecture & Workflows

### 2.1 Owner Code Generation & Lifecycle
```
[Owner Registers / Logs In]
          │
          ▼
Generate Unique 8-Digit Numerical Code (e.g., "7824-9102")
          │
          ├────────► Stored in Firestore: `owners/{ownerUid}/propertyCode`
          │
          ├────────► Displayed prominently in Landlord Profile & Settings
          │
          └────────► Action: [Copy Code] / [Share on WhatsApp] / [Regenerate Code]
```

* **Regeneration Rule:** If owner taps **"Regenerate Code"**, the old code becomes invalid immediately for *new join requests*. Already approved active tenants remain linked until removed or shifted.

---

### 2.2 Renter Onboarding & Approval Flow
```
[Renter Installs App]
          │
          ▼
Login Screen ──► Choose: "I am a Tenant / Renter (किरायेदार)"
          │
          ▼
Authenticate via Phone Number or Google Sign-In
          │
          ▼
Screen: "Connect to Your Landlord"
          │
          ├── Input: 8-Digit Owner Code (e.g., "78249102")
          └── Input: Room Number (e.g., "102")
          │
          ▼
[System creates Join Request: Status = "PENDING"]
          │
          ├── Renter Screen: "Waiting for Landlord Approval... (मालिक से अनुमति की प्रतीक्षा है)"
          │
          ▼
[Owner Notification in App]
          │
          ▼
Owner Dialog: "Renter Join Request"
          │
          ├── Details: Rahul Sharma (+91 9876543210), Room 102
          ├── Action 1: [✅ Approve & Assign Room]
          └── Action 2: [❌ Reject]
          │
          ▼
If Approved:
  - Renter's UID is bound to Room 102 in Room/Renter Database
  - Renter's app immediately unlocks Room 102 Self-Service Dashboard!
```

---

### 2.3 Self-Service Sub-Meter Billing Workflow
```
[Month-End Billing Period]
          │
          ▼
Renter opens App ──► Sees Room 102 Details:
  - Fixed Monthly Rent: ₹6,000
  - Last Month Meter Reading: 240.0 kWh
  - Electricity Unit Rate: ₹9.0 / unit
          │
          ▼
Renter clicks: "मीटर बिल बनाएँ (Generate Electricity / Combined Bill)"
          │
          ├── Step 1: Takes photo of sub-meter proof
          ├── Step 2: Enters current reading: 295.0 kWh
          └── Auto-calculated:
                Units Consumed = 55.0 kWh
                Electricity Cost = 55 × ₹9 = ₹495
                Fixed Water Charge = ₹100
                Total Bill = ₹6,595
          │
          ▼
Renter clicks: "बिल सबमिट करें (Submit Bill)"
          │
          ├── Photo uploaded directly to Owner's Google Drive:
          │     `SmartRentManager/Meter_Readings/102_Rahul_meter_bill_Nov_2026.jpg`
          │
          └── Bill saved in Database with:
                `generatedBy = "RENTER"`
                `meterPhotoUri = <Drive Web Link>`
                `status = "UNPAID"`
          │
          ▼
Owner Dashboard updates instantly:
  - Shows Bill Generated for Room 102
  - Owner can click "मीटर फोटो देखें" to verify proof with 1 tap!
```

---

### 2.4 Historical Submeter Photo Proof Viewing (पुराने महीने का मीटर फोटो देखना)
```
[Renter opens Past Bills / History (पुराने बिल)]
          │
          ▼
Select any previous month (e.g., "October 2026", "September 2026")
          │
          ▼
Bill Details Screen:
  - Reading: Previous 190 kWh ➔ Current 240 kWh (Units: 50 kWh)
  - Amount: ₹450 Electricity + ₹6,000 Rent
          │
          ▼
Button: [📸 मीटर फोटो देखें (View Meter Photo)]
          │
          ▼
Full-screen Zoomable Dialog opens:
  - Displays high-resolution meter photo taken during that bill generation
  - Stored permanently in Owner's Google Drive (`SmartRentManager/Meter_Readings`)
  - Benefits:
      1. Renter cross-verifies reading if they feel bill was high or confused
      2. Landlord & Renter dispute-free verification
      3. Both Owner and Tenant can inspect past proof anytime
```

---

## 3. Database Schema (Firestore & Room)

### Collection: `owners`
Document ID: `{ownerUid}`
```json
{
  "ownerUid": "firebase_uid_123",
  "ownerEmail": "krankushpatel@gmail.com",
  "ownerName": "Ankush Kumar",
  "ownerPhone": "+919876500000",
  "propertyCode": "78249102",
  "codeCreatedAt": 1731000000000,
  "driveRootFolderId": "1aBc...",
  "driveMeterFolderId": "1xYz...",
  "activeRoomsCount": 12
}
```

### Collection: `join_requests`
Document ID: `{requestId}`
```json
{
  "requestId": "req_88291",
  "ownerUid": "firebase_uid_123",
  "propertyCode": "78249102",
  "renterUid": "renter_uid_456",
  "renterName": "Rahul Sharma",
  "renterPhone": "+919876543210",
  "renterEmail": "rahul@gmail.com",
  "requestedRoom": "102",
  "status": "PENDING",
  "createdAt": 1731020000000,
  "reviewedAt": null
}
```

### Collection: `renters` (Under Owner)
Document ID: `{renterId}`
```json
{
  "id": 102,
  "ownerUid": "firebase_uid_123",
  "linkedRenterUid": "renter_uid_456",
  "roomNumber": "102",
  "fullName": "Rahul Sharma",
  "mobileNumber": "9876543210",
  "monthlyRent": 6000.0,
  "electricityUnitRate": 9.0,
  "fixedWaterCharge": 100.0,
  "currentDueBalance": 0.0,
  "status": "ACTIVE"
}
```

### Collection: `bills`
Document ID: `{billId}`
```json
{
  "id": 501,
  "ownerUid": "firebase_uid_123",
  "renterId": 102,
  "roomNumber": "102",
  "billMonthYear": "November 2026",
  "rentAmount": 6000.0,
  "previousElectricityMeter": 240.0,
  "currentElectricityMeter": 295.0,
  "electricityUnits": 55.0,
  "electricityCost": 495.0,
  "waterCharge": 100.0,
  "totalBillAmount": 6595.0,
  "paidAmount": 0.0,
  "status": "UNPAID",
  "generatedBy": "RENTER",
  "meterPhotoUri": "https://drive.google.com/...",
  "createdDate": 1731050000000
}
```

---

## 4. Phased Implementation Roadmap

### Phase 1: Landlord 8-Digit Property Code
- Add `propertyCode: String` to Owner Profile & Firestore `owners/{uid}`.
- Auto-generate an 8-digit unique code on first landlord setup.
- Add **Property Code Card** in Landlord Header & Profile:
  - Big bold code: `8492 - 3105`
  - [📋 Copy] and [📲 Share via WhatsApp] buttons.
  - [🔄 Regenerate Code] button with confirmation dialog.

### Phase 2: Renter Login & Welcome Mode
- Update `LoginScreen.kt` with clear segmented tabs:
  - **"मकान मालिक (Landlord)"** (Standard Admin Dashboard)
  - **"किरायेदार (Tenant / Renter)"**
- Renter logs in via Google / Phone, enters Owner's 8-Digit Code and Room Number.
- Saves request to `join_requests` collection in Firestore.

### Phase 3: Landlord Approval Management
- Notification badge & banner on Landlord Dashboard:
  - *"1 नया किरायेदार जुड़ने का अनुरोध (Rahul Sharma, Room 102) -> [देखें व अनुमति दें]"*
- Approval dialog:
  - Landlord can confirm or adjust room assignment, or reject.
  - Upon approval, sets `status = "APPROVED"` and links renter UID to `RoomEntity` & `RenterEntity`.

### Phase 4: Renter Self-Service Dashboard
- Clean, focused tenant UI:
  - Shows current room rent, electricity rate, and previous meter reading.
  - Camera / Gallery picker for sub-meter proof.
  - Automatic unit and amount calculation.
  - Uploads photo directly to Landlord's Google Drive (`SmartRentManager/Meter_Readings`).
  - Generates official monthly bill.

### Phase 5: Mutual Verification & Instant Notification
- Landlord dashboard instantly receives bill entry with "Generated by Tenant" tag.
- WhatsApp invoice sharing directly to tenant with payment UPI QR.

---

## 5. Security & Edge Case Defenses

| Threat / Edge Case | Built-in Protection |
|---|---|
| Stranger enters 8-digit code | **Owner Gate:** No data is visible. Renter remains in PENDING state until owner clicks Approve. |
| Tenant changes rooms | Owner clicks "Reassign Room" or Renter submits new join request; old link is popped. |
| Owner wants new code | 1-tap "Regenerate Code" creates a fresh 8-digit code without affecting existing approved tenants. |
| Duplicate bill in same month | System checks `billMonthYear == currentMonth`; if bill already exists (generated by owner or tenant), restricts duplicate creation. |
| Zero Server Storage Cost | Sub-meter photos stream directly into Owner's personal Google Drive via Google Drive API v3. |
| Tenant vacates room / deleted | **Instant Delink:** Renter loses live meter & billing access, but retains permanent read-only stay ledger & landlord contact. |

---

## 6. Room Vacating, Delinking & Past Stay History (कमरा छोड़ने, डी-लिंक व पास्ट हिस्ट्री नियम)

### 6.1 Delinking Triggers & Immediate Effects
When a tenant leaves a room, either through:
1. **Landlord Action:** Landlord marks tenant as checked out / deletes tenant from active roster.
2. **Tenant Action:** Tenant clicks "कमरा खाली करें (Vacate Room / Leave)".

#### Immediate System Actions:
* **Active Connection Severed:** The link between `renterUid` and the active `roomNumber` is instantly deleted (`linkedRenterUid = null`).
* **Room Availability:** The room is immediately marked as **Vacant / Available** (`isOccupied = false`) in the landlord's overview.
* **Access Revocation:** The ex-tenant can no longer submit meter readings, generate bills, or view current electricity unit rates for that property.

---

### 6.2 What the Ex-Tenant Retains (Read-Only Stay History)
Instead of an empty screen, the tenant's app transitions to a clean, professional **"Past Stay Certificate / History (कमरे का पिछला विवरण)"**:

1. **Room & Duration Details:**
   * Room Number (e.g., Room 102) & Property Name.
   * Period of Stay: e.g., *"15 Jan 2025 से 31 Oct 2026 (कुल 21 महीने)"*.
2. **Clean Text Ledger Summary (भुगतान का पूरा ब्योरा):**
   * 💵 **कुल किराया भुगतान (Total Rent Paid):** ₹1,26,000
   * ⚡ **कुल बिजली बिल (Total Electricity Paid):** ₹9,450
   * 💧 **कुल पानी का बिल (Total Water Paid):** ₹2,100
   * 🛡️ **सिक्योरिटी डिपॉजिट स्टेटस (Security Deposit):** ₹6,000 (Refunded / Adjusted)
   * 📜 **Dues Status:** "No Dues Pending / चुकता (All Clear)"
3. **Owner Contact Card (मालिक का संपर्क विवरण):**
   * Landlord Name (e.g., Ankush Kumar)
   * Landlord Phone Number (e.g., `+91 98765 43210`)
   * **1-Tap Quick Actions:**
     * [📞 कॉल करें (Call Landlord)]
     * [💬 व्हाट्सएप मेसेज (WhatsApp Message)]

---

### 6.3 Future Re-Joining & Returning Tenants (वापस आकर रहने की सुविधा)
* If the ex-tenant decides to rent a room again in the future (same room or another room):
  1. The tenant opens their existing app/profile.
  2. Taps **"नया कमरा जोड़ें / फिर से जुड़ें (Connect to Landlord)"**.
  3. Enters the Owner's current 8-digit property code and desired room number.
  4. Landlord receives the join request and clicks **Approve**.
  5. The tenant is seamlessly relinked to the new room, while their previous stay history remains archived in their personal timeline.

---

## 7. Schema for Past Renter History (Firestore: `past_stay_history`)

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
