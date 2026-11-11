# Premium Features & UX Elevation: Instant WhatsApp Reminders, Upcoming Dues Widget & Annual Analytics

Elevate **Room Rent Manager** with three powerful workflow automation and analytical tools that dramatically streamline the landlord's daily routine:
1. **WhatsApp Rent Reminder with 1-Tap UPI Payment Link**: Formatted WhatsApp message with direct UPI link (`upi://pay?pa=...`) so tenants can pay in 1 tap via Google Pay, PhonePe, or Paytm.
2. **Dashboard Upcoming Rent Due Widget**: Prominent dashboard card showing tenants with pending or upcoming dues with instant 1-tap reminder and collect buttons.
3. **Annual P&L & Vacancy Loss Analytics**: Comprehensive yearly financial summary in the Reports tab breaking down total income, maintenance, and exact revenue lost due to vacant rooms.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> The following user choices were confirmed during Phase 1 clarification:

- **Confirmed Workflow Feature**: WhatsApp rent reminder with auto-generated UPI payment link (`upi://pay`).
- **Confirmed UX Upgrade**: Dashboard Upcoming Rent Due widget displaying due dates and instant 1-tap reminder actions.
- **Confirmed Financial Report**: Annual Income & Occupancy Loss Analytics (P&L + Vacancy Cost calculation).

---

## 1. Overview & Core Concept

- **What It Does**:
  - Turns rent collection from a manual multi-step chore into a single-tap action directly from the dashboard.
  - Sends tenants a polished WhatsApp message containing the exact breakdown (Rent, Meter units, Prior balance) and a clickable UPI link.
  - Gives landlords clear annual tax-ready summaries and highlights how much money vacant rooms are costing them.
- **Target Persona**: Busy landlords and property managers managing single or multi-floor rental properties.
- **Key Value**: Speeds up cash collection cycles by up to 3x and provides instant visibility into vacancy leaks.

---

## 2. User Experience & Visual Design

### 2.1 Dashboard: "Upcoming & Pending Dues" Widget
- **Location**: Placed on the main Dashboard right below the KPI Cashflow card.
- **Card Styling**: Rounded 18dp card with subtle amber/rose alert border and a live badge counting how many tenants have dues.
- **Item Rows**:
  - Tenant avatar with room badge (e.g. `Room 102 - Ramesh`).
  - Due amount (`₹6,500`) with cycle due date tag (`Due on 5th` or `Overdue by 3 days`).
  - **1-Tap Quick Action Buttons**:
    - 🟢 **WhatsApp Icon**: Opens WhatsApp with pre-formatted message & UPI link.
    - 💵 **Collect Icon**: Opens Collect Payment dialog with tenant pre-selected.

### 2.2 WhatsApp Reminder with 1-Tap UPI Link
- **Message Content**:
  ```text
  🏠 Rent Reminder - Room [102]
  Hello [Ramesh Kumar],
  Your rent & utility bill for [October 2026] is due:

  • Room Rent: ₹5,000
  • Electricity (35 units): ₹350
  • Water / Other: ₹150
  ────────────────────────
  Total Due: ₹5,500

  👉 Pay instantly via UPI (GPay/PhonePe/Paytm):
  upi://pay?pa=[upi_id]&pn=[Landlord]&am=5500&cu=INR&tn=Rent_Room102

  Thank you!
  [Landlord Name / Property]
  ```
- **Configurable UPI ID**: Landlords can save their UPI ID in Settings/Profile so all reminder links automatically credit their personal UPI ID.

### 2.3 Reports Tab: Annual P&L & Vacancy Loss Analysis
- **Annual Income Summary**:
  - Total Rent Collected, Total Utility Reconciled, Maintenance Costs, and Net Annual Profit.
- **Vacancy Cost Estimator**:
  - Calculates potential gross rent if 100% occupied vs. actual rent collected.
  - Highlights: `⚠️ ₹24,000 lost to vacancy this year (Avg 1.5 empty rooms)`.

### 2.4 Historical Submeter Photo Proof Viewing & Dual-Tier Storage Architecture
- **Single Scoped Location**: Consolidated inside the *Electricity Meter Readings* card in Bill Details.
- **Fullscreen HD Inspection**: Both Bill Generation and Bill Details provide tap-to-zoom fullscreen inspection of meter dials and digits.
- **Lightweight Firestore Storage (Zero Base64 in Database)**:
  - Firestore bill document stores only the clean, lightweight relative path string: `meter_photos/meter_bill_${renterId}_${monthYear}.jpg` (a few bytes, zero DB bloat).
- **Dual-Tier Image Storage (Local + Google Drive)**:
  - **Local Device Storage**: Image is saved in `context.filesDir/meter_photos/` with auto-downscaling for lightning-fast offline loading.
  - **Google Drive Storage**: Image is backed up to `SmartRentManager/Meter_Readings` for zero-cost permanent cloud backup.
- **Strict 1-to-1 Bill Scoping (Zero Cross-Bill Bleed)**:
  - Removed all broad matching fallbacks. Every photo lookup strictly requires the exact `renterId` and bill `monthYear`.
  - Drive queries strictly match `${cleanRoom}_${cleanName}_meter_bill_${cleanMonth}` — never searching generic queries.
  - Bills generated without a photo remain strictly blank without borrowing from previous months or other renters.
- **Complete Multi-Account Isolation**:
  - `signOut()` wipes all local cached meter photos and synced documents from internal storage.
  - `resetDriveSession()` resets all Google Drive OAuth tokens, folder IDs, and permission states to prevent cross-account leakage when switching Gmail accounts.
- **Drive Deduplication & Auto-Reupload Prevention**:
  - `uploadRenterDocumentToDrive` performs a pre-flight Drive search for `${cleanRoom}_${cleanName}_${docType}` and skips uploading if the file already exists on Drive.
  - In `RenterHistoryDialog`, viewing or restoring a photo from Drive sets `dynamicPhotoUri` locally for display without triggering any upload back to Google Drive.
- **Automatic Google Drive Deletion on Renter Removal**:
  - When a renter or past tenant is deleted, `deleteAllRenterFilesFromDrive` automatically queries Google Drive and deletes all of their tenant documents and meter reading photos. Local caches for that renter are also purged.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Native Android Intent URI for WhatsApp & UPI**
  - *Chosen Approach*: Use `Intent.ACTION_VIEW` targeting `https://api.whatsapp.com/send?phone=...` with standard UPI deep-link URL encoding.
  - *Why*: Requires zero third-party SMS gateways, zero external API keys, zero monthly fees, and works with 100% of Indian payment apps (GPay, PhonePe, Paytm, BHIM).
- **Decision 2: Seamless Landlord UPI ID Storage**
  - *Chosen Approach*: Persist `landlordUpiId` in existing `AppPreferences` and synchronize to Firestore profile document.
  - *Why*: Lightweight, private, and device-synced across reinstalls.

---

## 4. Technical Architecture & Component Flow

```
┌─────────────────────────────────────────────────────────────┐
│                       DashboardScreen                       │
│    ┌───────────────────────────────────────────────────┐    │
│    │     UpcomingDuesWidget (Horizontal / Carousel)    │    │
│    │     - Tenant Avatar, Room No, Amount Due          │    │
│    │     - [💬 WhatsApp Link]  [₹ Collect Payment]     │    │
│    └─────────────────────────┬─────────────────────────┘    │
└──────────────────────────────┼──────────────────────────────┘
                               │
                ┌──────────────┴──────────────┐
                ▼                             ▼
┌──────────────────────────────┐ ┌──────────────────────────────┐
│     WhatsAppReminderHelper   │ │     ReportsScreen P&L        │
│ - Builds structured receipt  │ │ - Annual aggregations        │
│ - Embeds upi://pay link      │ │ - Vacancy loss math          │
│ - Fires Intent.ACTION_VIEW   │ │ - Monthly bar comparison     │
└──────────────────────────────┘ └──────────────────────────────┘
```

---

## 5. Execution Steps

1. **UPI Preference & Reminder Utility**:
   - Add `landlordUpiId` to `AppPreferences.kt` and `RentViewModel.kt`.
   - Create `WhatsAppReminderUtils.kt` to generate standardized messages with UPI payment links.
2. **Dashboard Upcoming Dues Widget**:
   - Build `UpcomingDuesWidget` inside `DashboardScreen.kt` and `LedgerOverviewCards.kt`.
   - Wire 1-tap WhatsApp launch and payment collect triggers.
3. **Settings / Profile UPI Field**:
   - Add quick UPI ID input field in `ProfileDialog` / Settings so the landlord can configure their GPay/PhonePe ID.
4. **Annual Financial & Vacancy Loss Card**:
   - Add Annual P&L and Vacancy Cost visualization card in `ReportsScreen.kt`.
5. **Compilation & Verification**:
   - Run `compile_applet` to verify compilation and verify UI ergonomics.
