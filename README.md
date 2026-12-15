# Surfia

![Android](https://img.shields.io/badge/Android-11%2B%20(API%2030)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Cloudflare Workers](https://img.shields.io/badge/Cloudflare%20Workers-TypeScript-F38020?logo=cloudflare&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Spark%20Plan-FFCA28?logo=firebase&logoColor=black)

**Surfia** is an Android parental-control and child-safe internet monitoring application built with Kotlin, Jetpack Compose, Firebase, and Cloudflare Workers. It combines **Parent** (supervisor) and **Child** (protected device) modes in a single app to detect and block negative content in real time, deliver visual-evidence notifications, and analyze children's online activity trends.

---

## Table of Contents

- [Features](#features)
- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Documentation](#documentation)
- [Team](#team)

---

## Features

1. **Real-Time Content Detection & Blocking**
   - **Internal Safe Browser (`WebView`):** Blurs images until verified, checks domain names and page text as pages load, and either censors individual negative images (*"Gambar diblokir"* tile) or blocks the entire page (*"Konten Diblokir"*).
   - **Cross-App & Browser Monitoring (`AccessibilityService`):** Redirects external browsers into Surfia's browser and periodically captures screen frames (`takeScreenshot()`) in third-party apps (e.g., social media) to detect harmful content (`pornografi`, `judi`, `kekerasan`).
   - **Tiered Classification Pipeline:** Evaluates per-child whitelist/blacklist rules first, then instant local `DomainKeywords`, followed by a **DeepSeek LLM** (`deepseek-flash` via JSON Mode) on Cloudflare Workers, with an **offline `KeywordClassifier` fallback** when the network or API is unavailable.

2. **Visual-Evidence Notifications & Parental Decisions**
   - Automatically compresses incident screenshots (`<= 720 px` JPEG, `< 700 KB`) and stores them in Firestore without requiring paid cloud storage.
   - Sends real-time push notifications via **FCM HTTP v1** to parent devices with quick actions (**Blokir** / **Izinkan**) and a detailed **Lakukan Tindakan** view.
   - Writes granular allow/block rules per child (`childId`) for specific pages, whole domains, or individual apps, synced in real time.

3. **Activity History & Trend Analytics**
   - Aggregates web visits (`visits`) and app usage (`appUsage`) into positive vs. negative ratios, 7-day daily charts, top negative categories, and risky hours.
   - Detects abnormal spikes in negative access attempts compared to previous periods.
   - Provides per-app usage duration, open counts, incident counts, and instant block/unblock controls.

---

## Architecture

```text
Child Device                           Cloudflare Worker (Free)              Parent Device
────────────                           ────────────────────────              ─────────────
Surfia Browser (WebView) ─┐ text/img ▶ /v1/classify/* ──▶ DeepSeek LLM (optional)
                          │ ◀ verdict  (Firebase ID token required)
  Room Rules Cache ◀──────┤ ◀ realtime ─ Firestore families/{uid}/rules ◀── decide() ── Lakukan Tindakan
  Block Screen / Tile     │            Firestore .../incidents (+ incidentScreenshots)
  Visits & App Usage ─────┴ report ────▶ /v1/incidents/{id}/notify ──▶ FCM v1 Push ──▶ Notifikasi
                                       └─ Firestore .../visits & appUsage ──────────▶ Home & Laporan
```

- **Offline-First Sync:** Parent and child UIs read reactively from a local **Room** database (`surfia.db`), synchronized in real time with **Cloud Firestore**.
- **Zero-Cost Backend Design:** Designed to run on **Firebase Spark** (Auth, Firestore, FCM) and **Cloudflare Workers Free Plan**.

For a deep dive into the system flow, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Tech Stack

### Android Application (`app/`)
- **Language & UI:** Kotlin `2.3.21`, Jetpack Compose (Material 3, Navigation 3)
- **Concurrency & State:** Kotlin Coroutines, `StateFlow`, `SavedStateHandle`
- **Local Persistence:** Room `2.8.5` (KSP)
- **Web & Monitoring:** AndroidX WebKit, Android `AccessibilityService`
- **Backend Services:** Firebase Authentication, Cloud Firestore, Firebase Cloud Messaging (`firebase-bom: 35.1.0`)
- **SDK:** `minSdk = 30` (Android 11), `targetSdk = 37`, `compileSdk = 37`

### Serverless Backend (`worker/`)
- **Runtime:** Cloudflare Workers (TypeScript, Wrangler)
- **AI Moderation:** DeepSeek Open Platform (`deepseek-flash`, JSON Mode)
- **Auth & Messaging:** `jose` (Firebase ID Token verification), Firestore REST API, FCM HTTP v1 API, Resend (optional verification emails)
- **Testing:** Vitest

---

## Project Structure

```text
Surfia/
├── app/                    # Android application (Kotlin + Jetpack Compose)
│   └── src/main/java/com/ayomancing/surfia/
│       ├── classifier/     # Tiered classifier, DomainKeywords, offline KeywordClassifier
│       ├── child/          # Child mode, SurfiaBrowserScreen, SurfiaAccessibilityService
│       ├── data/           # Room database, Firestore repositories, ReportAggregator
│       ├── notifications/  # FCM service, IncidentNotifier, DecisionReceiver
│       └── ...             # Parent dashboard, auth, navigation, UI components
├── worker/                 # Cloudflare Worker backend (TypeScript)
│   ├── src/                # Routes, DeepSeek client, FCM notifier, auth verification
│   ├── wrangler.toml       # Worker configuration & environment variables
│   └── package.json        # Worker scripts (dev, build, test, deploy)
├── docs/
│   ├── ARCHITECTURE.md     # Detailed system architecture & function specs
│   └── SETUP.md            # Step-by-step Firebase & Cloudflare setup guide
├── firestore.rules         # Firestore security rules
├── firestore.indexes.json  # Firestore composite indexes
└── firebase.json           # Firebase project configuration
```

---

## Getting Started

### Prerequisites
- **Android Studio** (latest stable) with JDK 11+
- **Android Device or Emulator** running **Android 11 (API 30)+** with Google Play Services
- **Node.js `22.12+`** (for building and deploying the Cloudflare Worker)
- **Firebase Project** (Spark free plan) & **Cloudflare Account** (Free plan)

### 1. Android App Setup
1. Clone this repository:
   ```bash
   git clone https://github.com/tauwus/Surfia.git
   cd Surfia
   ```
2. Create a Firebase project, register the Android app (`com.ayomancing.surfia`), and place `google-services.json` inside `app/`.
3. *(Optional)* Configure your Worker URL in `local.properties` (if omitted, the app falls back to its offline keyword classifier):
   ```properties
   surfia.apiUrl=https://your-worker.workers.dev
   ```
4. Build and run via Android Studio, or from the terminal:
   ```bash
   ./gradlew assembleDebug
   ./gradlew testDebugUnitTest
   ```

### 2. Cloudflare Worker Setup (`worker/`)
1. Install dependencies:
   ```bash
   cd worker
   npm install
   ```
2. Configure secrets with Wrangler (`GOOGLE_SERVICE_ACCOUNT`, and optionally `DEEPSEEK_API_KEY` and `RESEND_API_KEY`):
   ```bash
   npx wrangler secret put GOOGLE_SERVICE_ACCOUNT
   npx wrangler secret put DEEPSEEK_API_KEY
   ```
3. Run locally, test, or deploy:
   ```bash
   npm run dev        # Start local dev server
   npm run test       # Run Vitest unit tests
   npm run typecheck  # Run TypeScript check
   npm run deploy     # Deploy to Cloudflare Workers
   ```

For complete step-by-step instructions, follow [docs/SETUP.md](docs/SETUP.md).

---

## Documentation

- [System Architecture](docs/ARCHITECTURE.md)
- [Backend & App Setup Guide](docs/SETUP.md)

---

## Team

Developed by **Kelompok 2** - Mata Kuliah Pengembangan Aplikasi Perangkat Bergerak (TIF-F), Fakultas Ilmu Komputer, Universitas Brawijaya:

- **Aditya Ahmad Riza Ramadhan** (`245150200111051`)
- **Andi Zhafif Raissa Prayata** (`245150207111085`)
- **Herdy Madani** (`245150207111074`)
- **Noval Abimanyu Sufyan Pratama** (`245150207111075`)
