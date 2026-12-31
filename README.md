# HealthBridge — Samsung Health ↔ Google Fit Sync App

An offline-first Android companion app (Kotlin + Jetpack Compose + **Health Connect 1.1.0**) that connects **Samsung Health** and **Google Fit** cleanly — plus fills the #1 gap native sync misses: **importing historical Samsung Health `.zip`/`.csv` exports into Health Connect without duplicates**.

---

## Why this architecture?

- **Google Fit REST API & legacy SDK:** Google closed new developer sign-ups on May 1, 2024 as it migrates to Health Connect / Google Health.
- **Samsung Health Data SDK:** Requires Samsung partner approval for direct reads.
- **Health Connect (official Android bridge):** Works with zero approvals, 100% locally on device, and already connects both Samsung Health and Google Fit for live syncing.
- **What HealthBridge adds:**
  1. **Live Sync Dashboard:** Reads Health Connect records grouped by source package (`com.sec.android.app.shealth` vs. `com.google.android.apps.fitness`), verifies 7-day sync freshness, and flags overlapping step counts.
  2. **Guided Setup Checklist:** Step-by-step setup with direct launch shortcuts to Health Connect, Samsung Health, and Google Fit + permission & `>30d` history access management.
  3. **Historical ZIP/CSV Importer:** Parses real Samsung Health exports (`Settings → Download personal data`) handling metadata headers, trailing commas, time offsets, and sleep-stage joins, with dry-run preview, category toggles, "skip existing days" protection, and deterministic `clientRecordId` upserts so re-importing never creates duplicates.
  4. **Background Sync Monitor (WorkManager):** Optional periodic check every 6/12/24h that sends a local notification if Samsung Health or Google Fit stops writing data.
  5. **CSV / JSON Snapshot Export:** Back up readable summaries from Health Connect anytime.
  6. **Zero cloud / Zero tracking:** No `INTERNET` permission, no servers, no analytics.

---

## Project Layout

```text
samsung-fit-sync/
├── .github/workflows/build-apk.yml   # Automated CI: unit tests + debug APK artifact
├── app/                              # Android Jetpack Compose + Health Connect 1.1.0 app
│   └── src/
│       ├── main/java/com/healthbridge/sync/
│       │   ├── data/                 # HealthConnectManager, SamsungHealthParser, Mapper, ExportManager, SyncStore
│       │   ├── model/                # Pure-Kotlin DTOs & UI/domain models
│       │   ├── worker/               # SyncCheckWorker (WorkManager)
│       │   ├── ui/                   # Theme, MainViewModel, Dashboard, Setup, Import, Logs
│       │   ├── MainActivity.kt
│       │   └── PermissionsRationaleActivity.kt
│       └── test/java/com/healthbridge/sync/
│           └── SamsungHealthParserTest.kt
├── web-preview/index.html            # Zero-dependency offline browser preview & CSV inspector
└── README.md
```

---

## Supported Data Types

| Metric | Live Monitoring | Samsung ZIP/CSV Import | Source File Pattern |
| :--- | :---: | :---: | :--- |
| Steps, Distance, Active Calories | Yes | Yes | `pedometer_day_summary` (preferred) / `step_daily_trend` |
| Heart Rate | Yes | Yes | `heart_rate` |
| Sleep + Stages (Awake/Light/Deep/REM) | Yes | Yes | `sleep` + `sleep_stage` |
| Workouts / Exercise Sessions | Yes | Yes | `exercise` (19 type codes mapped) |
| Weight | Yes | Yes | `weight` |
| Blood Oxygen (SpO2) | Yes | Yes | `oxygen_saturation` |
| Water Intake | Yes | Yes | `water_intake` |
| Proprietary Samsung Scores (Energy/Sleep Score) | No | No | Never exported to Health Connect by Samsung |

---

## Quick Start

### 1. Test your Samsung Health CSV export right now (no Android Studio needed)
Open `web-preview/index.html` in any browser to preview the UI and inspect real Samsung Health `.csv` files offline.

### 2. Build the Android APK

**Option A — GitHub Actions (easiest, no local SDK needed):**
1. Push this folder to a new GitHub repository.
2. Open **Actions → Build HealthBridge APK**.
3. Wait ~2–3 minutes and download the **`HealthBridge-debug-apk`** artifact (`app-debug.apk`).

**Option B — Android Studio locally:**
1. Open `C:\Users\anshm\.gemini\antigravity\scratch\samsung-fit-sync` in Android Studio (Ladybug or newer, JDK 17).
2. Let Gradle sync (Android Studio automatically pulls Gradle 8.9 / generates wrapper JAR if needed).
3. Run **Build → Build Bundle(s) / APK(s) → Build APK(s)** or run `gradle testDebugUnitTest assembleDebug` if Gradle 8.9 is installed.

### 3. Install APK onto your Android phone via ADB
You already have `platform-tools` in `C:\Users\anshm\.gemini\antigravity\scratch\tools\platform-tools`:

```powershell
# Enable USB Debugging on your phone first
& "C:\Users\anshm\.gemini\antigravity\scratch\tools\platform-tools\adb.exe" devices
& "C:\Users\anshm\.gemini\antigravity\scratch\tools\platform-tools\adb.exe" install -r "path\to\app-debug.apk"
```

### 4. Set up sync on your phone
1. Launch **HealthBridge** → go to **Setup**.
2. Confirm **Health Connect** is available (built in on Android 14+; install from Play Store on Android 9–13).
3. Open **Samsung Health → Menu (⋮) → Settings → Health Connect → Allow all**.
4. Open **Google Fit → Profile → Settings → Sync Fit with Health Connect**. *(Tip: turn off Fit's own activity tracking if Samsung Health already tracks your steps to prevent double-counting.)*
5. Back in **HealthBridge**, tap **Grant Access** (and optionally **Allow >30d History** for reading/deduplicating past months).
6. For older data, open **Samsung Health → Settings → Download personal data**, then choose the `.zip` in HealthBridge's **Import** tab.

---

## Requirements & Notes
- **Android 9+ (`minSdk 28`)**, targeting **Android 15 (`targetSdk 35`)**.
- Re-importing the same Samsung Health export safely upserts via deterministic `clientRecordId` values rather than duplicating records.
- For Google Play publishing, update `PermissionsRationaleActivity` to display your public privacy policy URL matching your Play Console listing.
