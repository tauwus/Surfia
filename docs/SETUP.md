# Setup backend Surfia ($0: Firebase Spark + Cloudflare Workers)

Panduan ini menjelaskan cara menjalankan Surfia dengan backend sungguhan, langkah demi langkah. Kerjakan berurutan dari atas ke bawah. Gambaran sistemnya ada di [ARCHITECTURE.md](ARCHITECTURE.md).

Total waktu: sekitar 30–45 menit untuk pertama kali.

## Daftar isi

0. [Gambaran singkat](#0-gambaran-singkat)
1. [Yang perlu disiapkan](#1-yang-perlu-disiapkan)
2. [Project Firebase](#2-project-firebase-paket-spark)
3. [Cloudflare Worker](#3-cloudflare-worker)
4. [Hubungkan aplikasi](#4-hubungkan-aplikasi-android)
5. [Cara menguji](#5-cara-menguji)
6. [Biaya](#6-biaya)
7. [Batasan](#7-batasan-yang-perlu-diketahui)
8. [Masalah umum](#8-masalah-umum)

## 0. Gambaran singkat

Semua layanan di bawah ini memakai paket gratis dan **tidak butuh kartu kredit**:

| Bagian | Layanan | Paket gratis |
|---|---|---|
| Login, verifikasi email, database, push notification | **Firebase Spark**: Authentication, Firestore, Cloud Messaging (FCM) | Firestore: 50 ribu baca, 20 ribu tulis, dan 20 ribu hapus per hari, plus penyimpanan 1 GiB. Auth, email verifikasi, dan FCM gratis. Email Surfia lewat Resend gratis sampai 3.000 per bulan. |
| Server (klasifikasi, kirim push) | **Cloudflare Workers** (paket Free) | 100 ribu request per hari. |
| Klasifikasi konten | **LLM DeepSeek** (DeepSeek Open Platform), *opsional* | Berbayar per token dari saldo deposit, ada syarat data, lihat [Biaya](#6-biaya). Tanpa key, aplikasi memakai filter kata kunci offline. |

Alurnya:

```
HP (aplikasi Surfia) ──► Firebase Auth       daftar, login, email verifikasi
        │           ──► Firestore           data keluarga, aturan, insiden, screenshot
        └──────────────► Cloudflare Worker  klasifikasi (LLM DeepSeek) dan kirim push
                              │
                              ├──► Firestore REST + FCM (pakai service account)
                              └──► DeepSeek API (opsional)
```

**Firebase wajib untuk menjalankan aplikasi.** Tambahkan `app/google-services.json` dari Firebase Console sebelum menjalankan Surfia. Build masih dapat dibuat tanpa file tersebut, tetapi aplikasi akan menampilkan error konfigurasi Firebase saat dibuka.

## 1. Yang perlu disiapkan

| Kebutuhan | Keterangan |
|---|---|
| Akun Google | Untuk Firebase. Akun Gmail pribadi sudah cukup. |
| Akun Cloudflare | Daftar gratis di <https://dash.cloudflare.com/sign-up>, lalu verifikasi email-nya. |
| **Node.js 22.12 atau lebih baru** | Hanya dipakai di komputer untuk build dan deploy Worker, bukan di HP. Unduh versi LTS dari <https://nodejs.org>. Cek dengan `node -v`. |
| **Android Studio** | Versi terbaru, untuk menjalankan aplikasi. |
| HP Android atau emulator | **Android 11 (API 30) atau lebih baru**, dengan **Google Play** (dibutuhkan untuk push notification). Deteksi konten di dalam aplikasi lain (tangkapan layar) butuh Android 11. |

> Semua perintah di panduan ini bisa dijalankan di **Terminal Android Studio** (tab *Terminal* di bawah), PowerShell, atau Git Bash, kecuali yang ditandai khusus.

## 2. Project Firebase (paket Spark)

> **Tentang nama menu.** Console Firebase sekarang mengelompokkan menu di panel kiri berdasarkan kategori. Nama di panduan ini mengikuti tampilan terbaru. Kalau console kalian masih tampilan lama, padanannya:
>
> | Tampilan terbaru | Tampilan lama |
> |---|---|
> | **Security → Authentication** | Build → Authentication |
> | **Databases & Storage → Firestore** | Build → Firestore Database |
>
> **Project settings** selalu dibuka lewat ikon **⚙** di samping *Project Overview* di bagian atas panel kiri.
>
> Label tombol dan langkah wizard kadang berubah sedikit. Kalau menu tidak ketemu, pakai kotak pencarian di bagian atas console, lalu ketik misalnya "Authentication".

### 2.1 Buat project

1. Buka <https://console.firebase.google.com> dan login dengan akun Google.
2. Klik tombol untuk membuat project baru (**Create a project**, **Add project**, atau sejenisnya).
3. Isi nama project, misalnya `surfia`. Firebase membuat **Project ID** dari nama itu, misalnya `surfia-1a2b3`. Project ID tidak bisa diubah nanti.
4. Centang persetujuan, lalu **Continue**.
5. Kalau ditawari fitur tambahan seperti **Gemini** atau **Google Analytics**, matikan saja. Surfia tidak membutuhkannya.
6. Klik **Create project**, tunggu sampai selesai, lalu **Continue**.

Project baru otomatis memakai paket **Spark** (gratis). Labelnya terlihat di bagian bawah panel kiri. **Jangan klik Upgrade.**

### 2.2 Daftarkan aplikasi Android

1. Di halaman **Project Overview**, klik ikon **Android** atau **+ Add app → Android**.
2. **Android package name**: isi persis **`com.ayomancing.surfia`**. Huruf besar-kecil berpengaruh, dan nilai ini tidak bisa diubah setelah didaftarkan.
3. **App nickname**: bebas, misalnya `Surfia`.
4. **Debug signing certificate SHA-1**: boleh dikosongkan. Login email/password tidak membutuhkannya.
5. Klik **Register app**.
6. Klik **Download google-services.json**.
7. Pindahkan file itu ke folder **`app/`** di proyek, sejajar dengan `app/build.gradle.kts`:
   ```
   Surfia/
   ├── app/
   │   ├── build.gradle.kts
   │   ├── google-services.json   ← di sini
   │   └── src/
   └── build.gradle.kts
   ```
8. Langkah berikutnya di wizard (menambah plugin dan library ke Gradle) **lewati saja** dengan **Next** sampai selesai. Semuanya sudah ada di proyek. Plugin Google Services hanya aktif kalau file `google-services.json` ada.

`google-services.json` sudah di-ignore oleh git, jadi tidak ikut ter-commit.

### 2.3 Aktifkan login Email/Password

1. Panel kiri: **Security → Authentication**.
2. Kalau muncul tombol **Get started**, klik.
3. Buka tab **Sign-in method**.
4. Di daftar penyedia login, pilih **Email/Password**.
5. Nyalakan **Email/Password**. Kalau ada pilihan kedua, *Email link (passwordless sign-in)*, **biarkan mati**; Surfia tidak memakainya.
6. Klik **Save**.

### 2.4 Atur email verifikasi (opsional)

Email verifikasi dikirim oleh Firebase Auth sendiri, gratis di paket Spark. Aplikasi meminta bahasa Indonesia, jadi isinya otomatis memakai terjemahan Indonesia dari Firebase.

Kalau mau mengubah nama pengirim atau isinya:

1. **Security → Authentication → tab Templates**.
2. Pilih **Email address verification**, lalu klik ikon pensil.
3. Ubah **Sender name** (misalnya `Surfia`) dan **Subject** sesuai keinginan, lalu **Save**.

Di paket Spark, Firebase tidak bisa mengirim kode 6 digit. Yang tersedia adalah **link verifikasi**. Tanpa pengaturan tambahan, pengirimnya `noreply@<project-id>.firebaseapp.com` (sering masuk spam), dan link-nya membuka halaman Firebase di browser.

Template ini tidak wajib diubah. Surfia mengirim email verifikasinya sendiri dari `surfia.my.id`, dengan link yang langsung membuka aplikasi ([langkah 3.8](#38-email-verifikasi-dari-domain-surfiamyid)). Email Firebase hanya dipakai sebagai cadangan.

### 2.5 Buat database Firestore

1. Panel kiri: **Databases & Storage → Firestore**.
2. Klik **Create database**.
3. Kalau diminta memilih **edition**, pilih **Standard edition**.
4. Kalau ada kolom **Database ID**, biarkan **`(default)`**. Worker hanya membaca database bernama `(default)`, jadi jangan diganti.
5. **Location**: pilih **`asia-southeast2 (Jakarta)`**. Lokasi **tidak bisa diubah** setelah database dibuat.
6. **Security rules**: pilih **Start in production mode**. Aturan yang sebenarnya dipasang di langkah 2.6.
7. Klik **Create**, lalu tunggu sampai halaman database terbuka.

### 2.6 Pasang aturan keamanan dan index

Pilih **salah satu** cara di bawah ini.

#### Cara A: lewat console (paling cepat)

**Aturan keamanan:**
1. **Databases & Storage → Firestore → tab Rules**.
2. Hapus semua isi editor, lalu salin seluruh isi file **`firestore.rules`** dari root proyek ke sana.
3. Klik **Publish**.

**Index:**
1. **Databases & Storage → Firestore → tab Indexes**.
2. Di bagian **Composite**, klik **Add index** (atau **Create index**).
3. Isi:
   | Kolom | Nilai |
   |---|---|
   | Collection ID | `visits` |
   | Field 1 | `childId`, **Ascending** |
   | Field 2 | `createdAt`, **Descending** |
   | Query scope | **Collection** |
4. Klik **Create**. Status index akan *Building* selama beberapa menit sampai menjadi *Enabled*.

#### Cara B: lewat Firebase CLI

Jalankan di root proyek:

```bash
npm install -g firebase-tools
```

```bash
firebase login
```

```bash
firebase use --add
```

Pilih project kalian dan beri alias `default`. Perintah ini membuat file `.firebaserc`, yang sudah di-ignore oleh git. Contoh isinya ada di `.firebaserc.example`.

```bash
firebase deploy --only firestore
```

Perintah terakhir memasang `firestore.rules` dan `firestore.indexes.json` sekaligus.

### 2.7 Pastikan Cloud Messaging aktif

Worker mengirim push lewat **FCM HTTP v1 API**. Di project baru, API ini biasanya sudah aktif. Cara memastikannya:

1. **⚙ → Project settings → tab Cloud Messaging**.
2. Di bagian **Firebase Cloud Messaging API (V1)**, statusnya harus **Enabled**.
3. Kalau tertulis *Disabled*, buka menu **⋮** di sebelahnya, lalu pilih opsi untuk membukanya di Google Cloud Console. Di sana, klik **Enable**, lalu tunggu beberapa menit.

Kalau masih ada bagian *Cloud Messaging API (Legacy)*, abaikan saja. API lama itu sudah dimatikan Google dan tidak dipakai Surfia.

### 2.8 Catat Project ID

1. **⚙ → Project settings → tab General**.
2. Salin nilai **Project ID**, misalnya `surfia-1a2b3`. Ini **bukan** *Project name* dan bukan *Project number*.

Nilai yang sama juga tertulis di `app/google-services.json` pada `"project_id"`.

### 2.9 Buat kunci service account

Worker memakai kunci ini untuk membaca Firestore dan mengirim FCM atas nama server.

1. **⚙ → Project settings → tab Service accounts**.
2. Pastikan yang terpilih **Firebase Admin SDK**.
3. Klik **Generate new private key**, lalu **Generate key**. Browser mengunduh file JSON, misalnya `surfia-1a2b3-firebase-adminsdk-xxxxx.json`.
4. **Simpan file ini di luar folder proyek**, misalnya `C:\Users\<nama>\keys\surfia-sa.json`.

> **Penting:** file ini memberi akses penuh ke seluruh project Firebase. **Jangan di-commit, jangan dikirim lewat chat, dan jangan dimasukkan ke aplikasi.** Kalau sampai bocor, hapus kuncinya di Google Cloud Console (*IAM & Admin → Service accounts → pilih akun → Keys*), lalu buat yang baru.

## 3. Cloudflare Worker

Worker adalah server kecil yang berjalan di Cloudflare. Kodenya ada di folder `worker/`.

### 3.1 Install dan login

Buka terminal, lalu masuk ke folder `worker/`:

```bash
cd worker
```

```bash
npm install
```

```bash
npx wrangler login
```

Browser akan terbuka. Login ke Cloudflare, lalu klik **Allow**. Kembali ke terminal; harus muncul pesan *Successfully logged in*.

Cek dengan:

```bash
npx wrangler whoami
```

### 3.2 Isi Project ID

Buka **`worker/wrangler.toml`**, lalu ganti nilai `FIREBASE_PROJECT_ID` dengan Project ID dari langkah 2.8:

```toml
[vars]
FIREBASE_PROJECT_ID = "surfia-1a2b3"
```

Nilai ini bukan rahasia, jadi aman ditulis di file.

### 3.3 Deploy pertama

Deploy dulu sebelum menyimpan secret. Dengan begitu Worker sudah ada di Cloudflare, dan langkah 3.4 tidak akan menanyakan apa pun.

```bash
npm run deploy
```

- Pada deploy pertama, Cloudflare mungkin meminta kalian membuat **subdomain workers.dev**, misalnya `namakalian`. Ikuti petunjuk di terminal. Subdomain ini hanya dibuat sekali per akun.
- Setelah selesai, Wrangler menampilkan URL seperti **`https://surfia-api.namakalian.workers.dev`**. Catat URL ini.

Setiap kali kode di `worker/` berubah, cukup jalankan `npm run deploy` lagi. Secret tidak perlu diisi ulang.

### 3.4 Simpan secret service account

Secret disimpan terenkripsi di Cloudflare dan tidak pernah ditulis ke file proyek. Setelah disimpan, Worker langsung memakainya, tanpa perlu deploy ulang.

File JSON service account terdiri dari banyak baris, dan menempelnya langsung di prompt sering hanya terbaca baris pertamanya. Karena itu, **kirim isi file lewat input**, bukan ditempel. Ganti path-nya dengan lokasi file dari langkah 2.9.

**PowerShell** (termasuk Terminal Android Studio di Windows):

```powershell
Get-Content -Raw "C:\Users\<nama>\keys\surfia-sa.json" | npx wrangler secret put GOOGLE_SERVICE_ACCOUNT
```

**Git Bash, macOS, atau Linux:**

```bash
npx wrangler secret put GOOGLE_SERVICE_ACCOUNT < ~/keys/surfia-sa.json
```

Cek bahwa secret sudah tersimpan:

```bash
npx wrangler secret list
```

Hasilnya harus menampilkan `GOOGLE_SERVICE_ACCOUNT`. Isinya tidak pernah ditampilkan.

### 3.5 Secret DeepSeek (opsional)

Klasifikasi konten memakai LLM **DeepSeek** lewat DeepSeek API. **Lewati langkah ini** kalau tidak ingin memakainya. Tanpa key ini, aplikasi memakai filter kata kunci offline, dan gambar tidak diperiksa.

1. Buka <https://platform.deepseek.com>, daftar atau login, lalu isi saldo di **Top up**. API DeepSeek tidak punya tier gratis; tanpa saldo setiap klasifikasi gagal (HTTP 402).
2. Buat API key di **API keys → Create new API key**. Key hanya ditampilkan sekali.
3. Jalankan:

   ```bash
   npx wrangler secret put DEEPSEEK_API_KEY
   ```

   Tempel key-nya saat diminta, lalu tekan Enter. Key ini hanya satu baris, jadi aman ditempel.
4. Model diatur di `worker/wrangler.toml` lewat variabel `DEEPSEEK_MODEL` (bawaan `deepseek-flash`). Model harus bisa membaca gambar: `deepseek-flash` bisa, `deepseek-v4-pro` tidak. Daftar model ada di <https://api-docs.deepseek.com/quick_start/pricing>. Setelah mengganti model, deploy ulang Worker.

Sebelum memakai DeepSeek, baca bagian [Biaya](#6-biaya): ada syarat soal data dan anak.

### 3.6 Cek Worker

Buka URL ini di browser:

```
https://surfia-api.namakalian.workers.dev/v1/health
```

Hasil yang benar:

```json
{"ok":true,"classifier":false,"model":"deepseek-flash"}
```

- `classifier: false` artinya klasifikasi AI tidak aktif, dan aplikasi memakai filter kata kunci. Ini normal kalau langkah 3.5 dilewati.
- `classifier: true` artinya `DEEPSEEK_API_KEY` sudah terpasang. `model` adalah model DeepSeek yang dipakai.
- `classifier: true` belum membuktikan key-nya benar. Kalau key salah, setiap klasifikasi gagal dan aplikasi diam-diam memakai filter kata kunci. Cek dengan `npx wrangler tail` dan cari baris `DeepSeek failed auth ...` (key salah) atau `DeepSeek failed billing ...` (saldo habis).

Endpoint ini tidak memeriksa service account, jadi hasil `ok: true` belum membuktikan secret di langkah 3.4 benar. Itu baru terbukti saat push pertama dikirim; pantau dengan `npx wrangler tail`.

Endpoint lain (`/v1/classify/...`, `/v1/incidents/...`) wajib membawa token login Firebase, jadi membukanya langsung di browser akan menghasilkan error. Itu normal.

Worker juga terlihat di dashboard Cloudflare (<https://dash.cloudflare.com>), di bagian Workers. Secret dan variabelnya ada di pengaturan Worker `surfia-api`.

### 3.7 Menjalankan Worker di komputer sendiri (opsional)

Untuk mengembangkan Worker tanpa deploy:

1. Buat file **`worker/.dev.vars`**. File ini sudah di-ignore oleh git.
2. Isi dengan format `NAMA=nilai`. JSON service account harus dijadikan **satu baris** dulu:
   ```bash
   node -e "console.log(JSON.stringify(require(process.argv[1])))" "C:\Users\<nama>\keys\surfia-sa.json"
   ```
   Salin hasilnya ke `.dev.vars` di antara tanda kutip tunggal:
   ```
   GOOGLE_SERVICE_ACCOUNT='{"type":"service_account",...}'
   DEEPSEEK_API_KEY=isi-kalau-ada
   ```
3. Jalankan `npm run dev`. Worker berjalan di `http://localhost:8787`.

Perintah lain di `worker/`:

| Perintah | Fungsi |
|---|---|
| `npm test` | Menjalankan unit test. |
| `npm run typecheck` | Cek tipe TypeScript. |
| `npm run build` | Cek tipe, lalu bundling tanpa deploy (hasil di `dist/`). |
| `npx wrangler tail` | Melihat log Worker yang sudah di-deploy secara langsung. |

### 3.8 Email verifikasi dari domain surfia.my.id

Template email Firebase tidak bisa diedit, dan action URL-nya juga tidak bisa diganti di Console (muncul *An error occurred updating action URL*). Jadi **Surfia mengirim email verifikasi dan email reset kata sandinya sendiri**:
1. Aplikasi meminta Worker (`POST /v1/auth/send-verification`).
2. Worker meminta Firebase membuat kode verifikasi tanpa mengirim email.
3. Worker mengirim email bertampilan Surfia lewat **Resend**, dari `noreply@surfia.my.id`.

Hasil akhirnya:
- Link di email berbentuk `https://surfia.my.id/auth/action?mode=verifyEmail&oobCode=…` (verifikasi) atau `…?mode=resetPassword&oobCode=…` (reset kata sandi, lewat `POST /v1/auth/send-password-reset`, tanpa login).
- Untuk reset, Worker selalu menjawab "terkirim", juga untuk email yang tidak terdaftar, supaya tidak bisa dipakai mengecek email siapa yang punya akun. Batasnya 1 email per menit dan 5 per jam per alamat, serta 10 per jam per IP.
- Link hanya dibuka di aplikasi kalau HP itu **memang yang sedang dalam proses** (Android App Links, lalu `EmailLinkActivity` memutuskan):
  - verifikasi: ada akun yang sedang masuk di HP itu dan email-nya belum terverifikasi. Layar Verifikasi Email lalu lanjut sendiri;
  - reset kata sandi: reset diminta dari HP itu dalam 1 jam terakhir.
  Di HP lain (HP kedua, HP anak), aplikasi tidak terbuka. Link diteruskan ke browser lewat `https://surfia.my.id/auth/web?...` (path yang tidak diklaim App Links, jadi tidak kembali ke aplikasi).
- Di browser (komputer, HP tanpa Surfia, atau HP lain), Worker menampilkan **halaman Surfia sendiri** (`worker/src/actionPage.ts`), bukan halaman Firebase: verifikasi dengan satu ketukan, atau form kata sandi baru, lengkap dengan keadaan link kedaluwarsa (bisa minta link reset baru) dan gangguan jaringan. Kode baru dipakai setelah pengguna mengetuk tombol, karena pemindai email ikut membuka link. Mode lain (ganti email, pemulihan) masih diteruskan ke halaman Firebase.
- Selama Resend belum siap (key belum dipasang atau domain belum terverifikasi), aplikasi otomatis memakai email bawaan Firebase. Jadi pendaftaran tidak pernah macet.

Semuanya gratis. Paket gratis Resend memberi 3.000 email per bulan, maksimal 100 per hari. Worker membatasi 1 email per menit dan 5 per jam per akun.

**Prasyarat:** domain `surfia.my.id` dikelola di Cloudflare, dan Worker `surfia-api` sudah punya custom domain `api.surfia.my.id` (dashboard Cloudflare → **Workers & Pages → surfia-api → Settings → Domains & Routes**). Cek dengan membuka `https://api.surfia.my.id/v1/health`.

#### a. Daftarkan sertifikat aplikasi (Worker)

Android hanya membuka link di aplikasi kalau domain-nya "mengakui" aplikasi itu, lewat file `https://api.surfia.my.id/.well-known/assetlinks.json` yang dibuat Worker. File itu berisi sidik jari (SHA-256) sertifikat yang menandatangani APK.

1. Ambil sidik jari debug key di komputer kalian:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
   ```
   Di Windows, `keytool` ada di `C:\Program Files\Android\Android Studio\jbr\bin\`. Salin baris **SHA256**.
2. Buka `worker/wrangler.toml` dan tambahkan sidik jari itu ke `ANDROID_CERT_SHA256`, dipisah koma. **Setiap anggota tim punya debug key sendiri**, jadi tambahkan punya semua anggota yang build aplikasi, dan nanti juga release key-nya. Sidik jari bukan rahasia, jadi aman di-commit.
3. Deploy dari folder `worker/`:
   ```bash
   npm run deploy
   ```
4. Buka `https://api.surfia.my.id/.well-known/assetlinks.json`. Harus tampil JSON berisi `com.ayomancing.surfia` dan sidik jari tadi.

#### b. Siapkan Resend dan domain pengirim

1. Daftar gratis di <https://resend.com/signup>, lalu verifikasi email akunnya.
2. Menu **Domains → Add Domain**, isi `surfia.my.id`. Region bebas; pilih yang terdekat, misalnya *Tokyo* atau *Singapore* kalau tersedia.
3. Resend menampilkan beberapa record DNS: **MX** dan **TXT** (SPF) untuk subdomain `send`, **TXT** DKIM (`resend._domainkey`), dan opsional **TXT** DMARC (`_dmarc`).
   - Ada tombol **Sign in to Cloudflare** untuk memasang semuanya otomatis; pakai itu kalau muncul.
   - Kalau tidak, buka dashboard Cloudflare: **surfia.my.id → DNS → Records → Add record**, lalu masukkan setiap record persis seperti yang ditampilkan Resend. Record TXT dan MX tidak punya pilihan proxy, jadi biarkan apa adanya.
4. Kembali ke Resend dan klik **Verify DNS Records**. Biasanya beberapa menit, paling lama 72 jam. Tunggu sampai statusnya **Verified**.
5. Menu **API Keys → Create API Key**. Nama bebas (misalnya `surfia-worker`), permission **Sending access**, domain `surfia.my.id`. Salin key-nya (diawali `re_`); key ini hanya tampil sekali.

#### c. Pasang key di Worker

Dari folder `worker/`:

```bash
npx wrangler secret put RESEND_API_KEY
```

Tempel key-nya saat diminta, lalu tekan Enter. **Jangan** tulis key ini di file mana pun atau di chat. Secret langsung aktif tanpa deploy ulang.

Pengirim dan host link diatur di `worker/wrangler.toml` (bukan rahasia):

```toml
EMAIL_FROM = "Surfia <noreply@surfia.my.id>"
EMAIL_LINK_HOST = "surfia.my.id"
```

Ubah lalu `npm run deploy` kalau mau mengganti nama pengirim.

Tampilan email-nya ada di `worker/src/verificationEmail.ts` (`verificationHtml`, `verificationText`) dan `worker/src/passwordResetEmail.ts` (`passwordResetHtml`, `passwordResetText`).

**Template Firebase tidak perlu diubah sama sekali.** Email bawaan Firebase hanya dipakai sebagai cadangan.

#### d. Aplikasi

Host link diatur di `local.properties` dan harus sama dengan `EMAIL_LINK_HOST` di Worker:

```
surfia.linkHost=surfia.my.id
```

Tanpa baris itu, aplikasi memakai host dari `surfia.apiUrl` (`api.surfia.my.id`). Host link harus mengarah ke Worker (custom domain di langkah prasyarat); `surfia.my.id` dan `api.surfia.my.id` sudah keduanya.

#### e. Cek di HP

1. Install aplikasi (Run ▶). Android memeriksa `assetlinks.json` saat aplikasi dipasang.
2. Cek hasilnya:
   ```bash
   adb shell pm get-app-links com.ayomancing.surfia
   ```
   Baris `api.surfia.my.id: verified` artinya sudah benar. Kalau tertulis `1024` atau `none`, cek ulang langkah a, lalu install ulang aplikasi.
3. Untuk menguji sebelum domain siap, paksa izinkan di emulator (Android 12+):
   ```bash
   adb shell pm set-app-links --package com.ayomancing.surfia 2 api.surfia.my.id
   ```
4. Daftar akun baru di aplikasi. Email yang datang harus dari **Surfia &lt;noreply@surfia.my.id&gt;** dengan tombol biru *Verifikasi email*.
   - Kalau yang datang masih dari `firebaseapp.com`, aplikasi sedang memakai cadangan. Lihat penyebabnya di `npx wrangler tail`: `Resend failed 403` berarti domain belum terverifikasi, `401` berarti key salah.

## 4. Hubungkan aplikasi Android

### 4.1 Isi alamat Worker

Buka **`local.properties`** di root proyek. File ini dibuat otomatis oleh Android Studio dan tidak ikut di-commit. Tambahkan satu baris di paling bawah, dengan URL dari langkah 3.3:

```
surfia.apiUrl=https://surfia-api.namakalian.workers.dev
```

Tanpa garis miring `/` di akhir juga tidak masalah.

Kalau baris ini tidak diisi, aplikasi tetap jalan dengan dua keterbatasan:
- Filter kata kunci dipakai, bukan LLM DeepSeek.
- Tidak ada push notification ke orang tua.

Login dan verifikasi email tetap berjalan, karena keduanya memakai Firebase langsung. Bedanya, email verifikasi yang dikirim adalah email bawaan Firebase, bukan email Surfia dari `surfia.my.id`.

### 4.2 Sync dan jalankan

1. Di Android Studio: **File → Sync Project with Gradle Files**. Langkah ini wajib setiap kali `google-services.json` atau `local.properties` berubah.
2. Siapkan perangkat:
   - **HP sungguhan:** aktifkan *Developer options* dan *USB debugging*, lalu sambungkan lewat USB.
   - **Emulator:** **Tools → Device Manager → + → Create Virtual Device**. Pilih misalnya *Pixel 8*, lalu pilih system image **API 35 atau lebih baru** dengan label **Google Play**. Emulator di bawah API 30 tidak bisa dipakai, karena aplikasi butuh minimal Android 11 (API 30).
3. Pilih perangkatnya di toolbar atas, lalu klik **Run ▶**.

### 4.3 Pastikan Firebase terhubung

1. Di aplikasi, **Daftar** dengan email sungguhan.
2. Di console Firebase, buka **Security → Authentication → tab Users**. Email tadi harus muncul di daftar.
3. Buka **Databases & Storage → Firestore → tab Data**. Harus ada koleksi `families` dengan satu dokumen yang ID-nya sama dengan *User UID* di tab Users.

Kalau email tidak muncul di tab Users, pastikan `google-services.json` berada di folder `app/` dan Gradle sudah di-sync.

## 5. Cara menguji

> **Status saat ini:** Firebase Auth, Firestore, dan cache Room digunakan oleh aplikasi. Untuk klasifikasi DeepSeek dan push insiden, deploy Worker dan isi `surfia.apiUrl` di `local.properties`. Tanpa URL Worker, aplikasi masih dapat memakai filter kata kunci offline, tetapi klasifikasi gambar AI dan push insiden tidak tersedia. Pemantauan lintas aplikasi juga memerlukan izin Aksesibilitas dan perlu diuji di perangkat anak.

1. **Daftar dan verifikasi.** Daftar dengan email kalian, lalu buka email verifikasinya di HP yang sama; periksa juga folder spam. Ketuk link-nya: aplikasi Surfia terbuka, menampilkan "Email berhasil diverifikasi", lalu lanjut ke *Pilih Pengguna*. Kalau link dibuka di komputer, halaman Firebase yang memverifikasi; aplikasi mengecek otomatis beberapa detik sekali dan lanjut sendiri.
2. **HP orang tua.** Login, pilih *Orang Tua*, lalu izinkan notifikasi.
3. **HP anak.** Login dengan akun yang sama, pilih *Anak*, lalu pilih nama anaknya. Satu HP juga bisa dipakai bergantian lewat *Pilih Pengguna*.
4. **Uji pemblokiran.** Buka situs uji di browser Surfia. Konten negatif diblokir, dan orang tua menerima notifikasi.
5. **Pantau log Worker** selama pengujian, dari folder `worker/`:
   ```bash
   npx wrangler tail
   ```

## 6. Biaya

- **Firebase Spark dan Cloudflare Workers Free: $0.** Tidak ada kartu yang tersimpan, jadi kalian tidak bisa ditagih. Kalau kuota harian habis, layanan berhenti sampai kuota direset; tidak ada tagihan.
  - Pemakaian Firestore terlihat di **Databases & Storage → Firestore → tab Usage**.
  - Pemakaian Worker terlihat di dashboard Cloudflare (<https://dash.cloudflare.com>), di halaman Worker `surfia-api`.
- **DeepSeek API** untuk klasifikasi konten. Harga dan syarat bisa berubah, jadi cek <https://api-docs.deepseek.com/quick_start/pricing>.
  - **Tidak ada tier gratis.** Pemakaian dipotong dari saldo deposit di <https://platform.deepseek.com>. Kalau saldo habis, Worker gagal dengan 402, dan aplikasi memakai filter kata kunci.
  - `deepseek-flash` (per November 2026, per 1 juta token): input **US$0,30** (cache hit US$0,006), output **US$1,20**. Di luar jam sibuk harganya setengah. Jam sibuk: 01.00–04.00 dan 06.00–10.00 UTC, Senin–Jumat.
    - Satu halaman (dipotong 12.000 karakter, sekitar 3.000–4.000 token) kira-kira US$0,001. Instruksi sistem yang sama di setiap permintaan bisa kena harga cache hit.
    - Satu gambar paling banyak 1.024 token input, kira-kira US$0,0003–0,0005 per gambar atau screenshot.
    - Mode "thinking" dimatikan di Worker, jadi output hanya jawaban JSON pendek (sekitar 20 token).
  - Batas: 2.500 permintaan bersamaan per akun untuk `deepseek-flash`. Kalau lewat, Worker menjawab 429.
  - **Penting: syarat data dan anak.** Menurut syarat dan kebijakan privasi DeepSeek (<https://cdn.deepseek.com/policies/en-US/deepseek-open-platform-terms-of-service.html>):
    - Data diproses dan disimpan di **Republik Rakyat Tiongkok**. Tidak ada pilihan lokasi lain.
    - Kebijakan privasinya menyebut layanan DeepSeek **tidak ditujukan untuk anak** dan meminta data pribadi anak tidak dikirim. Surfia mengirim teks halaman dan screenshot dari HP anak, jadi pastikan pemakaian ini boleh sebelum dirilis ke pengguna sungguhan.
    - Pengembang aplikasi (kalian) yang bertanggung jawab memberi tahu pengguna dan meminta persetujuan untuk pemrosesan data ini.
    - Lama penyimpanan data API dan apakah data API dipakai untuk melatih model tidak disebut jelas.
  - Supaya tetap **$0** tanpa mengirim data ke DeepSeek, **jangan set `DEEPSEEK_API_KEY`**. Worker akan menjawab 503 untuk klasifikasi, dan aplikasi memakai filter kata kunci offline. Hasilnya kurang akurat, dan **gambar tidak diperiksa**.

## 7. Batasan yang perlu diketahui

- **Waktu CPU Worker.** Paket Free memberi sekitar 10 ms waktu CPU per request. Verifikasi token dan tanda tangan service account sudah dibuat ringan, tapi ini **belum diuji di Cloudflare sungguhan**. Kalau ada request yang gagal dengan "Exceeded CPU limit", lihat `npx wrangler tail`.
- **Screenshot bukti** disimpan sebagai JPEG kecil (maksimal 720 px, di bawah 600 KB) di Firestore `incidentScreenshots`. Firebase Storage memerlukan paket berbayar, jadi tidak dipakai.
- **Push notification** dikirim saat aplikasi anak memanggil `/v1/incidents/{id}/notify` setelah menyimpan insiden. Kalau panggilan itu gagal (misalnya offline), insiden tetap muncul di daftar Notifikasi, hanya tanpa push.
- **Batas email verifikasi.** Firebase membatasi jumlah email verifikasi per jam. Kalau terlalu sering ketuk *Kirim ulang*, tunggu beberapa saat.
- **Belum diuji:** aturan Firestore belum dijalankan di emulator, dan belum ada panggilan sungguhan ke Worker, Firestore REST, maupun FCM.

## 8. Masalah umum

| Gejala | Penyebab dan solusi |
|---|---|
| Aplikasi menampilkan error "Firebase is not configured" | Tambahkan `google-services.json` di folder `app/`, pastikan package name `com.ayomancing.surfia`, lalu sync Gradle dan jalankan ulang. |
| Build gagal: *No matching client found for package name* | Package name di console bukan `com.ayomancing.surfia`. Daftarkan ulang aplikasi Android dengan nama yang benar, lalu unduh `google-services.json` yang baru. |
| Klasifikasi selalu memakai kata kunci / tidak ada push | `surfia.apiUrl` belum ada di `local.properties`, atau Gradle belum di-sync. |
| `/v1/health` tidak bisa dibuka | URL salah, atau deploy belum selesai. Jalankan `npm run deploy` lagi dan salin URL dari hasilnya. |
| "Sesi tidak valid" (401) | `FIREBASE_PROJECT_ID` di `wrangler.toml` tidak sama dengan `project_id` di `google-services.json`. Perbaiki, lalu deploy ulang. |
| "Secret GOOGLE_SERVICE_ACCOUNT belum di-set" atau JSON tidak valid | Ulangi langkah 3.4. Pastikan isi file dikirim lewat input, bukan ditempel, supaya semua barisnya terbaca. |
| *Generate new private key* tidak bisa diklik / ditolak | Akun Google dari organisasi (kampus/kantor) kadang melarang pembuatan kunci. Pakai akun Gmail pribadi untuk membuat project. |
| `wrangler login` tidak membuka browser | Salin link yang tampil di terminal ke browser secara manual. |
| Email verifikasi tidak sampai | Cek folder spam. Worker membatasi 1 email per menit (5 per jam) per akun, dan Resend gratis maksimal 100 email per hari; tunggu sebentar lalu ketuk *Kirim ulang*. Status pengiriman ada di dashboard Resend → **Emails**. |
| Email datang dari `firebaseapp.com`, bukan `surfia.my.id` | Aplikasi memakai email cadangan Firebase. Penyebabnya `RESEND_API_KEY` belum dipasang, domain belum *Verified* di Resend, atau Worker belum di-deploy. Cek `npx wrangler tail` (langkah 3.8). |
| Sudah ketuk link, tapi masih diminta verifikasi | Tunggu beberapa detik dengan layar Verifikasi Email terbuka (aplikasi mengecek otomatis), atau keluar lalu masuk lagi. |
| Link verifikasi membuka browser, bukan aplikasi | App Links belum terverifikasi. Cek `adb shell pm get-app-links com.ayomancing.surfia`, pastikan sidik jari debug key kalian ada di `ANDROID_CERT_SHA256` (langkah 3.8a), deploy, lalu install ulang aplikasi. Beberapa aplikasi email membuka link di browser internalnya; tekan lama link-nya lalu pilih buka dengan Surfia. |
| "Link verifikasi sudah dipakai atau kedaluwarsa" | Link hanya bisa dipakai sekali dan berlaku terbatas. Ketuk *Kirim ulang* di aplikasi dan pakai email terbaru. |
| `PERMISSION_DENIED` di Firestore | Belum login, aturan dari `firestore.rules` belum di-*Publish*, atau data tidak sesuai skema. |
| `FAILED_PRECONDITION: The query requires an index` | Index `visits (childId, createdAt)` belum dibuat atau masih *Building*. Pesan error-nya biasanya berisi link langsung untuk membuat index. |
| Notifikasi tidak muncul di HP orang tua | Izin notifikasi ditolak, FCM API (V1) belum aktif (langkah 2.7), emulator tanpa Google Play, atau belum ada dokumen `families/{uid}/devices/{token}` dengan `role: "parent"`. |
