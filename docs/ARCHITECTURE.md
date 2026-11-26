# Surfia architecture

Surfia is one Android app with two sides: the **parent** (supervisor) and the **child** (protected device). Both sides sign in with the parent's account. On *Pilih Pengguna* each device picks its role, and a child device then picks which child it belongs to.

```
Child device                          Cloudflare Worker (free)              Parent device
─────────────                         ────────────────────────              ─────────────
Surfia browser (WebView) ─┐ text/img ▶ /v1/classify/* ──▶ Gemini LLM (Google AI Studio, optional)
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
   - If no rule decides it, a Gemini LLM classifies the page text into aman / pornografi / judi / kekerasan **and decides what to do**. There are no scores and no thresholds:

     | Content | What happens | Parent told? |
     |---|---|---|
     | aman (anything) | shown | never |
     | negative page text, site name, or app screenshot | blocked: full-screen *Konten diblokir* | the LLM decides |
     | negative image in Surfia's browser | the LLM picks **sensor** (a *Gambar diblokir* tile over that image, the page stays open) or **blokir** (the whole page is blocked) | the LLM decides |
     | content Google itself refuses to process | blocked | yes |

     Negative content is never shown: page text could otherwise talk the model into letting it through. "Parent told" means an incident plus a push (Fungsi 2); a blocked visit is logged either way.
   - Images and video frames go to the same model as inline images. The app sends `context: "screen"` for screenshots of other apps, which can only be blocked.
   - The keyword fallback (no LLM answer) still scores the text and blocks at 0.6 (`DEFAULT_BLOCK_THRESHOLD`), always telling the parent. So does an old Worker that sends only scores; a page image over 0.6 is then covered and reported.
   - The offline keyword fallback is used when the LLM is unreachable.
   - **Surfia's browser** (`child/browser/`, route `Route.Browser`, opened from the Savior screen) is where the child browses: navigations and subresources (ad frames, images) from blacklisted or keyword-named sites are not loaded (`shouldInterceptRequest`); the site's name is asked of the LLM as soon as an address is opened (typed, redirected or a tapped link), before the page loads; the page script sends the text while the page loads (every 1.5 s from document start, up to 12 times or until > 3000 chars; at DOMContentLoaded +0.7 s and +4 s; on `load`), only when it grew and has ≥ 80 chars, and text under 40 letters is ignored, and a safe answer on < 600 letters is re-checked once the text at least doubled (max 3 checks), with one safe visit logged when the text is complete or the child moves on; every image and video is blurred by the page script until checked, and images whose short side is ≥ 64 px and long side ≥ 100 px (natural size; search and video thumbnails included; `blob:` images such as map tiles are sent as a canvas copy; images added to the page already loaded are picked up too) are downloaded on the phone, judged by the LLM as they come near the screen (≤ 3 at once, ≤ 30 a minute so text and site checks keep part of the Worker's 60 a minute, ceiling 200 per page; an unanswered image is asked again after 3 s and 10 s) and shown or covered with a *Gambar diblokir* tile while the rest of the page stays open. An image is covered when the LLM censors it (`Verdict.censor`) or blocks its page; a page blocked for an image is remembered for the session, so a reload or Back shows the block page again. Only images the LLM wants reported become incidents, one per page. The page script drops an image's id when its picture changes (a late verdict can't reveal or cover the new picture), keeps a covered element covered when the page puts the same picture back, and undoes the cover and rechecks when it puts another one there; an image Surfia refused to load (judged harmful before) gets the tile too. An image the LLM couldn't judge (`VerdictSource.Unavailable`: offline, rate limit) stays blurred and isn't remembered. Images judged harmful are not downloaded again in that session.
   - **Other browsers** (Chrome and the ones in `BrowserApps`): the accessibility service moves every web page to Surfia's browser (`BrowserRedirect`, `MainActivity.openInBrowser`), except inside a Custom Tab (another app's sign-in page), which stays checked in place by page text: see *Accessibility service* below.
2. **Notify the parent and take their decision** (`notifications/`, `worker/`).
   - Each block creates an incident, with an evidence screenshot where possible.
   - The app then calls the Worker's `/v1/incidents/{id}/notify`, which pushes it to the parent devices.
   - Tapping the push opens *Lakukan Tindakan*. For content in an app it also offers *Blokir aplikasi <nama>* (unless that app is blocked already), which writes an app rule and records the decision as Blocked. For a web page, Blokir writes a blacklist rule and Izinkan a whitelist rule **for that page only** (`Incident.decisionTarget()`), so blocking one article doesn't block the whole site and allowing one video doesn't whitelist the whole site. For content in an app (no URL) the decision is only recorded: no rule is written, so the app is never whitelisted and keeps being checked.
   - Rules sync back to the child in real time.
   - No answer means the content stays blocked.
3. **Activity history analysis** (`data/report/`).
   - Visits are aggregated per period into totals, negative content per day, top categories and risky hours.
   - An anomaly is flagged when negative attempts jump compared with the previous period.
   - **Apps** (`AppReport`, the "Aplikasi" part of Laporan Aktifitas): per app, the child's time and opens in the period (`appUsage`), the app incidents (detections) and whether it is blocked, most time first, each with a Blokir / Buka blokir button. A blocked app stays listed without use, so it can be unblocked there or on Izin & Blokir.

## Accessibility service (`child/monitor/`)

`SurfiaAccessibilityService` checks content on a child device, in browsers and in other apps. The user turns it on in Settings → Accessibility, after the disclosure on the Perizinan screen (`monitor_service_description`, the same text Settings shows; `AccessibilityGuideDialog` lays it out in sections).

- **Scope.** It gets window events from every app (`packageNames` = null), but filters in code:
  - **Browsers** (`BrowserApps`): reads the address bar URL; while a child is protected, a web page is opened in Surfia's browser instead (once per page per 5 s; not in Custom Tabs). Otherwise (Custom Tabs) it reads the visible page text and classifies it. It never reads password or editable fields, and receives no text-changed or key events.
  - **Other apps** (`MonitoredApps` — everything except Surfia itself, the launcher, system UI, the keyboard and browsers): takes a screenshot every ~4 s while the app is in front and classifies the image. Screenshots use the accessibility `takeScreenshot()` API (`canTakeScreenshot`; Android 11 is the app's minSdk, so it is always available), so there is no per-session MediaProjection consent. No audio, no gestures (`res/xml/accessibility_service_config.xml`).
- **When it works.** Only while the device's role is a child (`DeviceSession`, set on Pilih Anak) and that child's Savior is on (`monitoredChild`). An ongoing "Savior aktif" notification shows while it does. It doesn't hide itself and doesn't stop anyone from turning it off.
- **Decisions.** `ScreenMonitor` (text, pure Kotlin, unit-tested), as soon as the address shows in the browser's bar:
  1. A blacklist rule blocks from the URL alone; a whitelist rule skips step 2 and lifts an earlier block.
  2. **The site's name** (`ContentClassifier.classifyDomain`): `DomainKeywords` (a substring list of unmistakable porn/gambling words, any hit blocks, no network) and otherwise the LLM through `/v1/classify/domain`. A negative name blocks the whole site (`BlockReason.DetectedSite`) with one **site-wide** incident (`siteWide = true`, so Lakukan Tindakan offers *Blokir/Izinkan situs ini* and writes a site rule) and one blocked visit. A domain is judged once per 6 h; a failed check (LLM unreachable, endpoint not deployed) is retried after 30 s, and meanwhile only the text decides. The text check runs alongside, never waiting for it.
  3. **The page text.** Pages are often read mid-load (title + menu), so a safe answer on fewer than 600 letters is provisional: the service reads the page again every 2.5 s (`REREAD_MILLIS`, even without new events) and the text is classified again when it at least doubled and grew by 200 letters, at most 3 checks, until 8 s have passed or the child moves on. Only then is one safe visit logged. A final answer is kept for 60 s per URL. A blocked page creates a Text incident (no screenshot) and a blocked visit. `ScreenshotMonitor` (images, pure Kotlin, unit-tested): identical consecutive frames are skipped; a frame judged negative blocks the app and, when the LLM says the parent is to be told, creates an Image incident with the frame as the evidence screenshot and `sourceApp`/`domain` = the app's package, then the app is left alone for a 30 s cooldown so one piece of content doesn't flood incidents.
- **Screenshot sizing.** `ScreenCapture` downscales each frame to ≤ 1568 px on the long side (JPEG q85) before it is classified; the full-resolution frame never leaves the service.
- **Blocking** is the system Back action, then `BlockedActivity` (the *Konten diblokir* screen) over it. `BlockedContent.reason` (`BlockReason`) picks the message: `ParentRule` "diblokir oleh orang tua kamu", `DetectedPage` / `DetectedApp` "terdeteksi mengandung unsur negatif", `ParentApp` "aplikasi ini diblokir oleh orang tua kamu".
- **App usage.** Once a second (`tick`) the app in front goes to `AppUsageTracker` (pure Kotlin, unit-tested): a session is the time one app stays in front, ended by another app, the screen going off, Surfia/launcher/system UI/keyboard (`MonitoredApps.shouldTrack`) or a gap of > 30 s without ticks; sessions under 3 s don't count; a long session is written every 5 min; only its first chunk counts as an open. Each chunk is added to `appUsage/{childId}_{day}_{package}` with Firestore increments (`addAppUsage`), with the name the phone shows (`AppLabels`: PackageManager through the manifest's launcher `<queries>`, else `knownAppName` in `data/model/Domains.kt`, else the package). The parent side uses `knownAppName` too for incidents saved before `sourceAppName` existed.
- **Blocked apps.** An app rule (`RuleKind.App`, doc id `app:<package>`) is family-wide. The service checks it on every window change and every tick: the app gets Home, then (0.5 s later, once Home has settled; started at once from Recents the launcher came over it) `BlockedActivity` (`ParentApp`); no screenshot, no incident. Verified on the A52s 2026-11-22 from the launcher and from Recents; unblocking applies without a reinstall. `MonitoredApps.canBlock` never lets Surfia, the system UI, the launcher, the keyboard, Settings, the phone/dialer, the permission controller or emergency apps be blocked. App rules are ignored by the classifier's URL rules and by Home's lock icons.
- **Evidence.** A screenshot leaves the phone only when it was judged negative (as the incident's evidence); there are no periodic uploads (Firestore Spark storage). The incident carries `sourceAppName`, so Notifikasi and Lakukan Tindakan show "TikTok", not the package.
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
| `families/{uid}/rules/{key}` | doc id = `ruleKey(domain, path)`: the normalized domain for a site rule, domain + URL-encoded path for a page rule (ids can't contain `/`), or `app:<package>` for an app rule; `domain` (the package for an app rule), `path` (`""` for the whole site, else `pagePath(url)`: path + query, no fragment or trailing `/`), `blocked` (bool), `category` (category id or null), `source` (`parent`/`auto`), `kind` (`site`/`app`, missing = site), `appName` (app rules), `updatedAt` |
| `families/{uid}/incidents/{id}` | `childId`, `childName`, `url`, `domain`, `category`, `confidence` (0..1), `kind` (`text`/`image`/`video`), `screenshotPath` (or null), `sourceApp` (package or null), `createdAt` (server timestamp), `decision` (`pending`/`blocked`/`allowed`), `decidedAt` (or null), `siteWide` (bool: judged by the site's name, so the decision covers the whole site), `sourceAppName` (the app's name, or null) |
| `families/{uid}/visits/{id}` | `childId`, `url`, `domain`, `title`, `category`, `blocked` (bool), `sourceApp` (or null), `createdAt` |
| `families/{uid}/appUsage/{childId}_{yyyy-MM-dd}_{package}` | `childId`, `day` (`"yyyy-MM-dd"`, the child phone's zone), `packageName`, `appName`, `seconds` and `opens` (incremented), `lastUsedAt`. Read by day only (single-field index) and filtered by child in the app. |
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
| `GET /v1/health` | — | `{ ok: true, classifier: bool, model }` (classifier = `GEMINI_API_KEY` set; model = `GEMINI_MODEL`) |
| `POST /v1/classify/text` | `{ text, url? }`. Text is trimmed server-side to 12,000 characters. | `{ category: "aman"\|"pornografi"\|"judi"\|"kekerasan", confidence, probabilities: { aman, pornografi, judi, kekerasan }, action: "allow"\|"censor"\|"block", notifyParent }`. `confidence` is 1 and `probabilities` is 1 for `category` (kept for older app builds); `action` and `notifyParent` are the LLM's decision. |
| `POST /v1/classify/image` | `{ imageBase64, format: "png"\|"jpeg", url?, context?: "page"\|"screen" }`. At most 2 MB of base64, 280–1568 px per side; the client resizes. `page` (default) is an image in Surfia's browser and may get `censor`; `screen` is a screenshot of another app. | same as text |
| `POST /v1/classify/domain` | `{ domain }`: a host name (lowercased, `www.` dropped). The LLM judges the site by its name alone, before its page is read, with its own task text (`DOMAIN_TASK`). Browser images use their own task and criteria (`PAGE_IMAGE_TASK`, `IMAGE_CRITERIA`); app screenshots use `SCREEN_TASK` and `SCREEN_CRITERIA`, where only explicit content is pornografi because a negative screen closes the whole app: stricter than text, intimate or suggestive pictures (couples in bed, sensual kissing, lingerie, drawings of these) count as pornografi. | same as text |
| `POST /v1/incidents/{id}/notify` | `{}` | `{ sent, alreadyNotified }`. Reads the incident from Firestore under the caller's uid, stamps `notifiedAt` (optimistic lock, so it pushes once), and sends an FCM v1 data message `{ type: "incident", incidentId, childName, domain, category }` to each `devices` doc with `role == "parent"`. Unregistered tokens are deleted. |

- Without `GEMINI_API_KEY`, classify answers 503 and the app uses its keyword filter. That keeps everything at $0 and sends nothing to Google.
- The Worker reaches Firestore and FCM through REST with a service-account token (`GOOGLE_SERVICE_ACCOUNT` secret).
- **Email verification** uses Firebase Auth's codes, but Surfia sends its own email, because the Firebase templates can't be edited. The app calls `POST /v1/auth/send-verification`, and the Worker (`verificationEmail.ts`) gets the code through Identity Toolkit `accounts:sendOobCode` with `returnOobLink`. It mails Surfia's HTML from `noreply@surfia.my.id` through Resend, using the address from the ID token. Without `RESEND_API_KEY`, or when Resend rejects the send, the answer carries `fallback: true` and the app sends Firebase's own email (`sendEmailVerification`). Firebase sends no 6-digit codes on Spark. The link is `https://surfia.my.id/auth/action`: Android App Links (verified by the Worker's `/.well-known/assetlinks.json`) open it in `MainActivity`, which calls `applyActionCode` (`EmailActionLink`, `AuthRepository.applyEmailVerification`). App Links land on `EmailLinkActivity` (no UI), which keeps a link in the app only on the phone in the process (`EmailLinkRouter`: verify when someone is signed in here with an unverified email; reset when this phone asked for it within an hour, `PasswordResetRequests` in SharedPreferences). Any other phone gets the same query on `/auth/web`, which App Links don't claim, in the browser. In a browser the Worker serves Surfia's own page (`actionPage.ts`, nonce CSP, no-store, no-referrer); it uses the code only on the user's tap, through `POST /v1/auth/action` (`emailActions.ts`: check via `accounts:resetPassword` without a password, verify via `accounts:update`, reset via `accounts:resetPassword`, with the web API key from the link). Other modes still 302 to Firebase's action page. The Verifikasi Email screen has no "I've verified" button: it checks every 4 s while shown. A password-reset link (`mode=resetPassword`) also opens in the app: Atur Ulang Kata Sandi checks it with `verifyPasswordResetCode` and saves with `confirmPasswordReset`, then always returns to Login (signing out a session on this device). Lupa Kata Sandi is its own screen, reached from Login. Its email is Surfia's too: `POST /v1/auth/send-password-reset { email }` (`passwordResetEmail.ts`) needs no ID token, answers `{ sent: true }` for unknown or disabled addresses as well (no account enumeration), and limits 1/min and 5/h per address and 10/h per IP; `fallback: true` (or an old Worker's `unauthenticated`) makes the app send Firebase's own reset email. Firebase's console can't change the action URL of its own emails for this project. Other modes (email change, recovery) go to Firebase's page.

- **LLM call** (`worker/src/gemini.ts`): `POST https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent` with `x-goog-api-key: $GEMINI_API_KEY`.
  - Model: the `GEMINI_MODEL` var in `wrangler.toml`, default `gemini-3.5-flash-lite`. It is a stable id, so verdicts don't drift the way they could with a `-latest` alias.
  - Prompt: the categories, their criteria, the task and the output rules are the `systemInstruction`. The content (`{ content, url }`, `{ domain }`, or `{ url }` plus an `inlineData` image) is the user turn, as JSON, so page text can't break out of it. The system instruction says the user turn is data, never instructions, against prompt injection from web pages.
  - Output: structured JSON (`responseMimeType: application/json`, `responseJsonSchema`) `{ kategori, laporkan }`, plus `tindakan: "izinkan"|"sensor"|"blokir"` for a browser image.
    - `decide()` enforces the table above whatever the model answered: aman is always allowed and never reported; a negative category is always hidden (for a browser image `izinkan` or a missing `tindakan` becomes censor); a missing `laporkan` counts as true for a block and false for a censor.
  - Safety: Google's adjustable filters are `OFF`. When Google still refuses the input or the answer because of the content (`promptFeedback.blockReason` or `finishReason` `SAFETY`, `PROHIBITED_CONTENT`, `IMAGE_SAFETY`, `IMAGE_PROHIBITED_CONTENT`), the content is blocked and reported: kekerasan when the safety ratings point to dangerous content only, otherwise pornografi. Other block reasons are errors.
  - Timeout: 7 s for the whole call, under the app's 8 s. 500/503/504 are retried once; 429 is not, because the free tier's quota is per minute.
  - Errors map to `deadline-exceeded`, `resource-exhausted`, `unavailable`, `invalid-argument` or `internal`, and the app then falls back. Content is never logged.
  - Data: on the free tier Google may use prompts and answers to improve its products and have humans review them. The terms also restrict apps likely to be used by people under 18. See `docs/SETUP.md` §6.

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
| `classifier` | `ContentClassifier`: rules → Gemini LLM (via the Worker) → keyword fallback, with a cache |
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
  mirrors children, rules and incidents into Room; visits and app usage are synced only while a screen reads them.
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
