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
   - First, the URL's domain is checked against the family's rules (whitelist/blacklist).
   - If no rule decides it, the page text is classified by Jev with one `choice` question (aman / pornografi / judi / kekerasan).
   - Images and video frames go through Jev's image input.
   - If the probability of a negative category is at or above the threshold (default 0.6), the content is blocked: a full-screen *Konten diblokir* page, or a *Gambar diblokir* tile over the image.
   - The offline keyword fallback is used when Jev is unreachable.
   - In other browsers (Chrome and the ones listed in `BrowserApps`), the accessibility service does the same for page text: see *Accessibility service* below.
2. **Notify the parent and take their decision** (`notifications/`, `worker/`).
   - Each block creates an incident, with an evidence screenshot where possible.
   - The app then calls the Worker's `/v1/incidents/{id}/notify`, which pushes it to the parent devices.
   - Tapping the push opens *Lakukan Tindakan*. Blokir writes a blacklist rule, Izinkan a whitelist rule.
   - Rules sync back to the child in real time.
   - No answer means the content stays blocked.
3. **Activity history analysis** (`data/report/`).
   - Visits are aggregated per period into totals, negative content per day, top categories and risky hours.
   - An anomaly is flagged when negative attempts jump compared with the previous period.

## Accessibility service (`child/monitor/`)

`SurfiaAccessibilityService` checks pages in other browsers on a child device. The user turns it on in Settings → Accessibility, after the disclosure on the Perizinan screen (`monitor_service_description`, the same text Settings shows).

- **Scope, on purpose small.** It gets window events from the browsers in `BrowserApps` only (`packageNames`, set in `onServiceConnected`). It reads the address bar URL and the visible page text. It never reads password or editable fields, receives no text-changed or key events, takes no screenshots and performs no gestures (`res/xml/accessibility_service_config.xml`).
- **When it works.** Only while the device's role is a child (`DeviceSession`, set on Pilih Anak) and that child's Savior is on (`monitoredChild`). An ongoing "Savior aktif" notification shows while it does. It doesn't hide itself and doesn't stop anyone from turning it off.
- **Decisions** are in `ScreenMonitor` (pure Kotlin, unit-tested): blacklist rule → block from the URL alone; otherwise the page text is classified at most once per URL per minute. A blocked page creates a Text incident with `sourceApp` = the browser's package (no screenshot) and a blocked visit; a safe page logs a visit. A parent whitelist rule lifts an earlier block.
- **Blocking** is the system Back action in the browser, then `BlockedActivity` (the *Konten diblokir* screen) over it.
- **Play Store.** Apps using the Accessibility API need the in-app prominent disclosure (the guide dialog) and the Accessibility declaration in Play Console. The declaration is not done yet.
- **Not covered yet.** Images and video in other browsers, evidence screenshots, pages whose address bar can't be read.
- **Not verified yet.** The service was not run against a real browser: the address bar ids in `BrowserApps` and the Back-then-block step still need a test on a device with the service switched on.

## Firestore schema

All documents live under the parent's uid.

| Path | Fields |
|---|---|
| `families/{uid}` | `name`, `email`, `phone`, `createdAt` |
| `families/{uid}/children/{childId}` | `name`, `birthDate` (`"yyyy-MM-dd"` or null), `gender` (`male`/`female`), `saviorActive` (bool), `createdAt` |
| `families/{uid}/rules/{domain}` | doc id = normalized domain (`normalizeDomain`); `domain`, `blocked` (bool), `category` (category id or null), `source` (`parent`/`auto`), `updatedAt` |
| `families/{uid}/incidents/{id}` | `childId`, `childName`, `url`, `domain`, `category`, `confidence` (0..1), `kind` (`text`/`image`/`video`), `screenshotPath` (or null), `sourceApp` (package or null), `createdAt` (server timestamp), `decision` (`pending`/`blocked`/`allowed`), `decidedAt` (or null) |
| `families/{uid}/visits/{id}` | `childId`, `url`, `domain`, `title`, `category`, `blocked` (bool), `sourceApp` (or null), `createdAt` |
| `families/{uid}/devices/{fcmToken}` | `role` (`parent`/`child`), `childId` (or null), `updatedAt` |

- **Times:** stored as Firestore `Timestamp` and mapped to `java.time.Instant`.
- **Category ids:** `aman`, `pornografi`, `judi`, `kekerasan` (`ContentCategory.id`).
- **Screenshots:** `families/{uid}/incidentScreenshots/{incidentId}` holds `jpeg` (Blob, ≤ 720 px wide, < 600 KB) and `createdAt`. The incident's `screenshotPath` is `incidentScreenshots/{incidentId}` when there is one. Firebase Storage isn't used because it needs the paid plan.
- **`notifiedAt`** on an incident is written only by the Worker, once, after it pushed the incident.
- **Security rules:** only the signed-in owner (`request.auth.uid == uid`) can read or write `families/{uid}/**`.

## Worker API (`worker/`, Cloudflare Workers free plan)

Every endpoint except `/v1/health` requires `Authorization: Bearer <Firebase ID token>`. The Worker verifies it against Google's securetoken keys (aud = project id) and takes the uid only from the token. Errors are `{ error: { code, message, details } }`, with the codes in `worker/src/errors.ts`.

| Endpoint | Body | Answer |
|---|---|---|
| `GET /v1/health` | — | `{ ok: true, classifier: bool }` (classifier = Jev key set) |
| `POST /v1/classify/text` | `{ text, url? }`. Text is trimmed server-side to 12,000 characters. | `{ category: "aman"\|"pornografi"\|"judi"\|"kekerasan", confidence, probabilities: { aman, pornografi, judi, kekerasan } }` |
| `POST /v1/classify/image` | `{ imageBase64, format: "png"\|"jpeg", url? }`. At most 2 MB of base64, 280–1568 px per side; the client resizes. | same as text |
| `POST /v1/incidents/{id}/notify` | `{}` | `{ sent, alreadyNotified }`. Reads the incident from Firestore under the caller's uid, stamps `notifiedAt` (optimistic lock, so it pushes once), and sends an FCM v1 data message `{ type: "incident", incidentId, childName, domain, category }` to each `devices` doc with `role == "parent"`. Unregistered tokens are deleted. |

- Without `TYPESAFE_API_KEY`, classify answers 503 and the app uses its keyword filter. That keeps everything at $0.
- The Worker reaches Firestore and FCM through REST with a service-account token (`GOOGLE_SERVICE_ACCOUNT` secret).
- **Email verification** is Firebase Auth's own link (`sendEmailVerification`), not the Worker. Firebase sends no 6-digit codes on Spark.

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
| `data/report` | Fungsi 3 aggregation (pure Kotlin, unit-tested) |
| `classifier` | `ContentClassifier`: rules → Jev (via the Worker) → keyword fallback, with a cache |
| `child/browser` | Surfia's child browser (WebView): text extraction, images hidden until checked, block page |
| `child/monitor` | The accessibility service for other browsers: screen reading, `ScreenMonitor`, block screen, status notification |
| `notifications` | FCM service, channels, incident notification with a deep link to *Lakukan Tindakan* |
| `navigation` | Navigation 3 routes and host |
| `di` | `AppContainer` |
| `ui` | Theme, components, stateless screens |
