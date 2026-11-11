# Rent Manager (Smart Room & Tenant Ledger)

An offline-first, cloud-synced Android application built for landlords and property managers to manage tenants, generate monthly rent & utility bills with sub-meter photo proofs, collect UPI payments via WhatsApp, and track occupancy analytics—with zero cloud storage fees.

---

## 🌟 Key Features

1. **Tenant & Room Lifecycle Management**:
   - Room-wise occupancy tracking, default rent, and electricity unit rates.
   - Tenant onboarding with Aadhaar front/back proofs, tenant photos, move-in dates, and security deposit tracking.
   - Tenant de-linking and checkout with automatic Google Drive document purge.

2. **Automated Monthly Billing & Sub-Meter Proofs**:
   - Split billing: Rent + Electricity (consumed units × rate) + Fixed Water + Miscellaneous charges.
   - Historical sub-meter photo capture with full-screen pinch-to-zoom inspection in both Bill Generator and Bill Details dialogs.
   - Automatic adjustment of advance credits or carry-forward of previous dues.

3. **WhatsApp Rent Reminders with 1-Tap UPI Deep Link**:
   - Generates formatted WhatsApp reminders containing complete cost breakdown and instant clickable UPI payment deep links (`upi://pay?pa=...`).

4. **Zero-Cost Dual-Tier Photo Storage Architecture**:
   - **Firestore Cloud DB**: Stores only lightweight relative path strings (`meter_photos/meter_bill_${renterId}_${cleanMonth}.jpg`) — keeping Firestore under free-tier limits without storing large Base64 blobs.
   - **Local Cache**: Auto-downscales and stores photos in `context.filesDir/meter_photos/` for fast, offline viewing.
   - **Personal Google Drive**: Automatically backs up documents and meter photos to the user's personal Google Drive folder (`SmartRentManager/Meter_Readings/` and `SmartRentManager/Tenant_Documents/`).
   - **Local-First Resolution & Auto-Restore**: When viewing a bill, the app checks local storage first (instant offline). If missing (e.g. after fresh install), it automatically downloads the photo from Google Drive in the background.
   - **Deduplication Check**: Ensures files already on Drive are never re-uploaded on viewing.

5. **Multi-Account & Multi-Tenant Isolation**:
   - Signing out purges local SQLite tables, deletes cached images, and resets Google Drive sessions so that another Google account never sees photos from a previous user.
   - When a tenant is deleted, all their documents and meter photos are deleted from Google Drive via the Drive API.

6. **Annual Analytics & Reports**:
   - Annual P&L cashflow summary, maintenance expenses, and vacancy revenue loss analysis.
   - Excel workbook export (`.xlsx`) and JSON cloud backup.

---

## 🛠️ Tech Stack & Architecture

- **Language**: Kotlin 100%
- **UI Framework**: Jetpack Compose (Material Design 3)
- **Local Database**: Room SQLite (DAOs, Entities, Coroutine Flow)
- **Authentication**: Firebase Authentication + Google Sign-In via Jetpack Credential Manager
- **Cloud Database**: Cloud Firestore (Real-time snapshot listeners & offline persistence)
- **Cloud Document Storage**: Google Drive API v3 (REST client via OkHttp)
- **Image Processing**: Android Bitmap + ExifInterface auto-rotation + progressive JPEG downscaling

---

## 🔐 Authentication vs. Authorization

This application employs **BOTH** Authentication and Authorization:

1. **Authentication ("Who are you?")**:
   - Handled via **Google Sign-In & Firebase Authentication** (`AuthManager.kt`).
   - Verifies the user's Google account identity and assigns a secure Firebase `uid`.

2. **Authorization ("What are you allowed to access?")**:
   - **Google Drive OAuth 2.0 Scope** (`https://www.googleapis.com/auth/drive.file`):
     Authorizes the app to create the `SmartRentManager` folder and upload/download/delete the user's tenant photos.
   - **Firestore Security Rules**:
     Restricts reads and writes so each landlord can only access documents under `/users/{userId}/...` where `request.auth.uid == userId`.

---

## 🚀 Setup & Installation (Android Studio)

### 1. Clone the Repository
```bash
git clone https://github.com/<your-username>/rent-manager.git
```

### 2. Signing Keystore & SHA-1 Alignment
The project is pre-configured with `debug.keystore` in the root folder:
- **Location**: `./debug.keystore`
- **Config**: Defined in `app/build.gradle.kts` under `debugConfig`
- **SHA-1 Fingerprint**: `33:13:81:5f:21:cf:f7:2f:cb:9a:20:d8:6b:48:79:af:ed:77:89:84`
- **Package Name**: `com.aistudio.roomrentmanager.ak`

This SHA-1 fingerprint is already registered in the Firebase project (`room-rent-ddfc8`) inside `app/google-services.json`.

### 3. Open and Build in Android Studio
1. Open Android Studio -> **File** -> **Open...** -> Select the project root folder.
2. Let Gradle sync dependencies.
3. Connect your Android device (or launch an Android emulator).
4. Click **Run** (`Shift + F10`).

---

## 📂 Project Structure

```
├── app/
│   ├── build.gradle.kts          # App dependencies & signing configs
│   ├── google-services.json      # Firebase configuration (room-rent-ddfc8)
│   └── src/main/
│       ├── AndroidManifest.xml   # Permissions (Internet, External Storage, Drive)
│       ├── java/com/example/
│       │   ├── MainActivity.kt   # Root Activity & navigation
│       │   ├── auth/             # AuthManager (Google Sign-In / Credential Manager)
│       │   ├── data/             # Room Database, DAOs, Entities, GoogleDriveRepository, FirestoreSyncRepository
│       │   ├── ui/               # Compose Screens (Dashboard, Bills, Renters, Expenses, Reports)
│       │   │   ├── components/   # AddBillDialog, RenterHistoryDialog, ImageCropperDialog, etc.
│       │   │   └── theme/        # Material 3 ColorScheme & Typography
│       │   ├── util/             # FileCompressionUtils, RentBillingUtils, ExcelWorkbookGenerator
│       │   └── viewmodel/        # RentViewModel (MVVM State Management)
│       └── res/                  # Drawables, mipmaps, strings.xml
├── debug.keystore                # Android debug keystore (SHA-1 verified with Firebase)
├── build.gradle.kts              # Root build script
├── settings.gradle.kts           # Plugin repositories & project naming
└── README.md
```

---

## 📄 License
This project is private and maintained for personal property management.
