# Surfia architecture

Surfia is one Android app with two sides: the **parent** (supervisor) and the **child** (protected device). Both sides sign in with the parent's account. On *Pilih Pengguna* each device picks its role, and a child device then picks which child it belongs to.

```
Child device                          Cloudflare Worker (free)              Parent device
─────────────                         ────────────────────────              ─────────────
Surfia browser (WebView) ─┐ text/img ▶ /v1/classify/* ──▶ Jev (TypeSafe, optional)
                          │ ◀ verdict  (Firebase ID token required)
  rules cache ◀───────────┤ ◀ realtime ─ Firestore families/{uid}/rules ◀── decide() ── Lakukan Tindakan
  block screen / image    │            Firestore .../incidents (+ incidentScreenshots)
  cover                   ├ reportIncident ▶ /v1/incidents/{id}/notify ──▶ FCM push ──▶ Notifikasi
  visits log ─────────────┘ logVisit ──▶ Firestore .../visits ─────────────────────────▶ Home, Laporan (Fungsi 3)

Firebase Spark (free): Auth (email/password + email verification link), Firestore, FCM.
```

## The three main functions (from the project report)

1. **Detect and block negative content** (`classifier/`, `child/browser/`, `child/monitor/`).
   - First, the URL is checked against the family's rules (whitelist/blacklist), then (in other browsers) the site's name: see *Accessibility service*. A rule covers either a whole site (`path` empty, added on Izin & Blokir) or one page (`path` set, written by a decision on an incident); on its own page a page rule beats the site's rule.
   - If no rule decides it, the page text is classified by Jev with one `choice` question (aman / pornografi / judi / kekerasan).
   - Images and video frames go through Jev's image input.
   - If the probability of a negative category is at or above the threshold (default 0.6), the content is blocked: a full-screen *Konten diblokir* page, or a *Gambar diblokir* tile over the image.
   - The offline keyword fallback is used when Jev is unreachable.
   - In other browsers (Chrome and the ones listed in `BrowserApps`), the accessibility service does the same for page text: see *Accessibility service* below.
2. **Notify the parent and take their decision** (`notifications/`, `worker/`).
   - Each block creates an incident, with an evidence screenshot where possible.
   - The app then calls the Worker's `/v1/incidents/{id}/notify`, which pushes it to the parent devices.
   - Tapping the push opens *Lakukan Tindakan*. For a web page, Blokir writes a blacklist rule and Izinkan a whitelist rule **for that page only** (`Incident.decisionTarget()`), so blocking one article doesn't block the whole site and allowing one video doesn't whitelist the whole site. For content in an app (no URL) the decision is only recorded: no rule is written, so the app is never whitelisted and keeps being checked.
   - Rules sync back to the child in real time.
   - No answer means the content stays blocked.
3. **Activity history analysis** (`data/report/`).
   - Visits are aggregated per period into totals, negative content per day, top categories and risky hours.
   - An anomaly is flagged when negative attempts jump compared with the previous period.

## Accessibility service (`child/monitor/`)

`SurfiaAccessibilityService` checks content on a child device, in browsers and in other apps. The user turns it on in Settings → Accessibility, after the disclosure on the Perizinan screen (`monitor_service_description`, the same text Settings shows; `AccessibilityGuideDialog` lays it out in sections).

- **Scope.** It gets window events from every app (`packageNames` = null), but filters in code:
  - **Browsers** (`BrowserApps`): reads the address bar URL and the visible page text, and classifies the text. It never reads password or editable fields, and receives no text-changed or key events.
  - **Other apps** (`MonitoredApps` — everything except Surfia itself, the launcher, system UI, the keyboard and browsers): takes a screenshot every ~4 s while the app is in front and classifies the image. Screenshots use the accessibility `takeScreenshot()` API (`canTakeScreenshot`; Android 11 is the app's minSdk, so it is always available), so there is no per-session MediaProjection consent. No audio, no gestures (`res/xml/accessibility_service_config.xml`).
- **When it works.** Only while the device's role is a child (`DeviceSession`, set on Pilih Anak) and that child's Savior is on (`monitoredChild`). An ongoing "Savior aktif" notification shows while it does. It doesn't hide itself and doesn't stop anyone from turning it off.
- **Decisions.** `ScreenMonitor` (text, pure Kotlin, unit-tested), as soon as the address shows in the browser's bar:
  1. A blacklist rule blocks from the URL alone; a whitelist rule skips step 2 and lifts an earlier block.
  2. **The site's name** (`ContentClassifier.classifyDomain`): `DomainKeywords` (a substring list of unmistakable porn/gambling words, any hit blocks, no network) and otherwise Jev through `/v1/classify/domain`. A negative name blocks the whole site (`BlockReason.DetectedSite`) with one **site-wide** incident (`siteWide = true`, so Lakukan Tindakan offers *Blokir/Izinkan situs ini* and writes a site rule) and one blocked visit. A domain is judged once per 6 h; a failed check (Jev unreachable, endpoint not deployed) is retried after 30 s, and meanwhile only the text decides. The text check runs alongside, never waiting for it.
  3. **The page text.** Pages are often read mid-load (title + menu), so a safe answer on fewer than 600 letters is provisional: the service reads the page again every 2.5 s (`REREAD_MILLIS`, even without new events) and the text is classified again when it at least doubled and grew by 200 letters, at most 3 checks, until 8 s have passed or the child moves on. Only then is one safe visit logged. A final answer is kept for 60 s per URL. A blocked page creates a Text incident (no screenshot) and a blocked visit. `ScreenshotMonitor` (images, pure Kotlin, unit-tested): identical consecutive frames are skipped; a frame judged negative creates an Image incident with the frame as the evidence screenshot and `sourceApp`/`domain` = the app's package, then the app is left alone for a 30 s cooldown so one piece of content doesn't flood incidents.
- **Screenshot sizing.** `ScreenCapture` downscales each frame to ≤ 1568 px on the long side (JPEG q85) before it is classified; the full-resolution frame never leaves the service.
- **Blocking** is the system Back action, then `BlockedActivity` (the *Konten diblokir* screen) over it. `BlockedContent.reason` (`BlockReason`) picks the message: `ParentRule` "diblokir oleh orang tua kamu", `DetectedPage` / `DetectedApp` "terdeteksi mengandung unsur negatif". It never claims the parent was notified, since FCM isn't wired yet.
- **Protection report.** While it protects a child, the service writes `protectionOn = true` and `protectionSeenAt` (server time) on the child doc every 15 min (`PROTECTION_REPORT_INTERVAL`), and `protectionOn = false` when it is unbound or destroyed. The parent's Data Anak shows `Child.protectionStatus(now)`: Aktif, Aksesibilitas mati (`ServiceOff`), Belum terhubung (`NotConnected`: no report yet, or none for 40 min) or Tidak aktif (Savior off). On the child device the Savior screen checks `isMonitorRunning()` (the running services from `AccessibilityManager`, not just the Settings switch) and shows *Belum berjalan* with a shortcut to Accessibility settings when Savior is on but the service doesn't run.
- **Turning Savior off** on the child device needs the parent account's password (`ParentPasswordDialog` → `AuthRepository.confirmPassword`, a Firebase re-authentication). Turning it on needs nothing. Turning it off from the parent's app is unchanged.
- **Play Store.** Apps using the Accessibility API need the in-app prominent disclosure (the guide dialog) and the Accessibility declaration in Play Console. The declaration is not done yet.
- **Not verified yet.** The service was not run on a device: the address bar ids in `BrowserApps`, the screenshot path (`takeScreenshot`, frame cadence, which apps `MonitoredApps` lets through, whether target apps use `FLAG_SECURE`) and the Back-then-block step still need testing on a real child device with the service switched on. Audio is intentionally left out for now.

## Firestore schema

All documents live under the parent's uid.

| Path | Fields |
|---|---|
| `families/{uid}` | `name`, `email`, `phone`, `createdAt` |
| `families/{uid}/children/{childId}` | `name`, `birthDate` (`"yyyy-MM-dd"` or null), `gender` (`male`/`female`), `saviorActive` (bool), `protectionOn` (bool, written by the child device), `protectionSeenAt` (server timestamp of its last report), `createdAt` |
| `families/{uid}/rules/{key}` | doc id = `ruleKey(domain, path)`: the normalized domain for a site rule, domain + URL-encoded path for a page rule (ids can't contain `/`); `domain`, `path` (`""` for the whole site, else `pagePath(url)`: path + query, no fragment or trailing `/`), `blocked` (bool), `category` (category id or null), `source` (`parent`/`auto`), `updatedAt` |
| `families/{uid}/incidents/{id}` | `childId`, `childName`, `url`, `domain`, `category`, `confidence` (0..1), `kind` (`text`/`image`/`video`), `screenshotPath` (or null), `sourceApp` (package or null), `createdAt` (server timestamp), `decision` (`pending`/`blocked`/`allowed`), `decidedAt` (or null), `siteWide` (bool: judged by the site's name, so the decision covers the whole site) |
| `families/{uid}/visits/{id}` | `childId`, `url`, `domain`, `title`, `category`, `blocked` (bool), `sourceApp` (or null), `createdAt` |
| `families/{uid}/devices/{fcmToken}` | `role` (`parent`/`child`), `childId` (or null), `updatedAt` |

- **Times:** stored as Firestore `Timestamp` and mapped to `java.time.Instant`.
- **Category ids:** `aman`, `pornografi`, `judi`, `kekerasan` (`ContentCategory.id`).
- **Screenshots:** `families/{uid}/incidentScreenshots/{incidentId}` holds `jpeg` (Blob, ≤ 720 px wide, < 600 KB) and `createdAt`. The incident's `screenshotPath` is `incidentScreenshots/{incidentId}` when there is one. Firebase Storage isn't used because it needs the paid plan.
- **`notifiedAt`** on an incident is written only by the Worker, once, after it pushed the incident.
- **Security rules:** only the signed-in owner (`request.auth.uid == uid`) can read or write `families/{uid}/**`.

## Worker API (`worker/`, Cloudflare Workers free plan)

Every endpoint except the GET ones (`/v1/health`, `/auth/action`, `/.well-known/assetlinks.json`) requires `Authorization: Bearer <Firebase ID token>`. The Worker verifies it against Google's securetoken keys (aud = project id) and takes the uid only from the token. Errors are `{ error: { code, message, details } }`, with the codes in `worker/src/errors.ts`.

| Endpoint | Body | Answer |
|---|---|---|
| `GET /v1/health` | — | `{ ok: true, classifier: bool }` (classifier = Jev key set) |
| `POST /v1/classify/text` | `{ text, url? }`. Text is trimmed server-side to 12,000 characters. | `{ category: "aman"\|"pornografi"\|"judi"\|"kekerasan", confidence, probabilities: { aman, pornografi, judi, kekerasan } }` |
| `POST /v1/classify/image` | `{ imageBase64, format: "png"\|"jpeg", url? }`. At most 2 MB of base64, 280–1568 px per side; the client resizes. | same as text |
| `POST /v1/classify/domain` | `{ domain }`: a host name (lowercased, `www.` dropped). Jev judges the site by its name alone, before its page is read, with its own instructions (`DOMAIN_INSTRUCTIONS`). | same as text |
| `POST /v1/incidents/{id}/notify` | `{}` | `{ sent, alreadyNotified }`. Reads the incident from Firestore under the caller's uid, stamps `notifiedAt` (optimistic lock, so it pushes once), and sends an FCM v1 data message `{ type: "incident", incidentId, childName, domain, category }` to each `devices` doc with `role == "parent"`. Unregistered tokens are deleted. |

- Without `TYPESAFE_API_KEY`, classify answers 503 and the app uses its keyword filter. That keeps everything at $0.
- The Worker reaches Firestore and FCM through REST with a service-account token (`GOOGLE_SERVICE_ACCOUNT` secret).
- **Email verification** uses Firebase Auth's codes, but Surfia sends its own email, because the Firebase templates can't be edited. The app calls `POST /v1/auth/send-verification`, and the Worker (`verificationEmail.ts`) gets the code through Identity Toolkit `accounts:sendOobCode` with `returnOobLink`. It mails Surfia's HTML from `noreply@surfia.my.id` through Resend, using the address from the ID token. Without `RESEND_API_KEY`, or when Resend rejects the send, the answer carries `fallback: true` and the app sends Firebase's own email (`sendEmailVerification`). Firebase sends no 6-digit codes on Spark. The link is `https://api.surfia.my.id/auth/action`: Android App Links (verified by the Worker's `/.well-known/assetlinks.json`) open it in `MainActivity`, which calls `applyActionCode` (`EmailActionLink`, `AuthRepository.applyEmailVerification`). Without the app, the Worker 302s to Firebase's own action page; it never applies codes itself, since mail scanners prefetch links. The Verifikasi Email screen has no "I've verified" button: it checks every 4 s while shown. A password-reset link (`mode=resetPassword`) also opens in the app: Atur Ulang Kata Sandi checks it with `verifyPasswordResetCode` and saves with `confirmPasswordReset`, then always returns to Login (signing out a session on this device). Lupa Kata Sandi is its own screen, reached from Login. Other modes (email change, recovery) go to Firebase's page.

- **Jev call:** `POST https://api.typesafe.ai/v1/systemone` with `Authorization: Bearer $TYPESAFE_API_KEY`.
  - Model: pinned `jev-1.14.0`.
  - Question: one `choice` question `kategori` with four criteria.
  - Images: sent in `assets` together with the header `TypeSafe-Danger-Zone-Images: true`. TypeSafe marks image input as not production-ready.
  - The response's `answers.kategori.probabilities` and `confidence` are returned as they are.

## Android packages

| Package | What |
|---|---|
| `data/model` | Domain models, `normalizeDomain` |
| `data` | `AuthRepository`, `FamilyRepository`, `DeviceSession` contracts |
| `data/firebase` | Firebase implementations (Auth, Firestore, screenshot shrinking) |
| `data/remote` | `SurfiaApi`, the HTTP client of the Worker |
| `data/demo` | In-memory implementations with sample data. Used when `app/google-services.json` is missing, so the app runs without a Firebase project. |
| `data/local` | Room cache (`surfia.db`): `FamilyDao`, entities, `CachedFamilyRepository` (see below) |
| `data/report` | Fungsi 3 aggregation (pure Kotlin, unit-tested) |
| `classifier` | `ContentClassifier`: rules → Jev (via the Worker) → keyword fallback, with a cache |
| `child/browser` | Surfia's child browser (WebView): text extraction, images hidden until checked, block page |
| `child/monitor` | The accessibility service for other browsers: screen reading, `ScreenMonitor`, block screen, status notification |
| `notifications` | FCM service, channels, incident notification with a deep link to *Lakukan Tindakan* |
| `navigation` | Navigation 3 routes, host, start route, stateful route composables (`OnboardingRoutes.kt`, `ParentRoutes.kt`) |
| `di` | `AppContainer` |
| `ui/viewmodel` | ViewModels; screen choices kept in `SavedStateHandle` |
| `ui` | Theme, components, stateless screens |

## Local cache (Room)

The parent screens read from Room, not from Firestore directly:

```
Firestore (or demo) ──listen──▶ CachedFamilyRepository ──replace──▶ Room (surfia.db)
                                        ▲                               │ Flow
                       writes ──────────┘                               ▼
                                                     ViewModel ──State──▶ stateless screen
```

- `CachedFamilyRepository` wraps the remote `FamilyRepository`. While an account is signed in it
  mirrors children, rules and incidents into Room; visits are synced only while a screen reads them.
- Writes (add child, rules, incident decisions) go to the server; the result comes back through
  the listener into Room, so there is one source of truth for the UI.
- The cache belongs to one account (`CacheOwnerEntity`). Signing out or a different account
  empties it. The schema has no migrations yet: a version change drops and rebuilds the tables,
  which is safe because everything in it can be downloaded again.
- The demo container uses an in-memory Room database.

## Navigation and state

- One Navigation 3 back stack (`SurfiaNavHost`). The start depends on what the device remembers
  (`startRoutes`): first launch → Welcome, signed out → Login, unverified → Verifikasi Email,
  parent → Home, child device → Savior, no role yet → Pilih Pengguna.
- Each entry gets its own saveable state and ViewModelStore. ViewModels keep the user's choices
  (selected child, period, tab, search, form fields; never passwords) in `SavedStateHandle`, so
  they come back after rotation and process death. Dialog visibility uses `rememberSaveable`.
- Route composables (in `navigation/`) own the ViewModel and turn its events into callbacks;
  screens in `ui/screens` only take state and lambdas.
- Signing out, or losing the session, forgets the device role and resets the stack to Login.
- Home, Data Anak and Profil are tabs: they cross-fade instead of sliding.
