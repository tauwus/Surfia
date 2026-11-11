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
| Login, verifikasi email, database, push notification | **Firebase Spark**: Authentication, Firestore, Cloud Messaging (FCM) | Firestore: 50 ribu baca, 20 ribu tulis, dan 20 ribu hapus per hari, plus penyimpanan 1 GiB. Auth, email verifikasi, dan FCM gratis. |
| Server (klasifikasi, kirim push) | **Cloudflare Workers** (paket Free) | 100 ribu request per hari. |
| Klasifikasi konten | **Jev (TypeSafe)**, *opsional* | **Berbayar** per token, lihat [Biaya](#6-biaya). Tanpa key, aplikasi memakai filter kata kunci offline. |

Alurnya:

```
HP (aplikasi Surfia) ──► Firebase Auth       daftar, login, email verifikasi
        │           ──► Firestore           data keluarga, aturan, insiden, screenshot
        └──────────────► Cloudflare Worker  klasifikasi (Jev) dan kirim push
                              │
                              ├──► Firestore REST + FCM (pakai service account)
                              └──► Jev / TypeSafe (opsional, berbayar)
```

**Mode demo.** Tanpa `app/google-services.json`, aplikasi berjalan di mode demo dengan data contoh. Di mode demo tidak ada email yang dikirim, dan verifikasi email langsung dianggap berhasil. Mode demo cocok untuk mencoba tampilan tanpa setup apa pun.

## 1. Yang perlu disiapkan

| Kebutuhan | Keterangan |
|---|---|
| Akun Google | Untuk Firebase. Akun Gmail pribadi sudah cukup. |
| Akun Cloudflare | Daftar gratis di <https://dash.cloudflare.com/sign-up>, lalu verifikasi email-nya. |
| **Node.js 22.12 atau lebih baru** | Hanya dipakai di komputer untuk build dan deploy Worker, bukan di HP. Unduh versi LTS dari <https://nodejs.org>. Cek dengan `node -v`. |
| **Android Studio** | Versi terbaru, untuk menjalankan aplikasi. |
| HP Android atau emulator | **Android 10 (API 29) atau lebih baru**, dengan **Google Play** (dibutuhkan untuk push notification). |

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

Di paket Spark, Firebase tidak bisa mengirim kode 6 digit. Yang tersedia adalah **link verifikasi**. Pengirimnya `noreply@<project-id>.firebaseapp.com`, dan email ini sering masuk folder spam.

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

### 3.5 Secret Jev (opsional, berbayar)

**Lewati langkah ini kalau ingin tetap $0.** Tanpa key ini, aplikasi memakai filter kata kunci offline.

Kalau memakai Jev, ambil API key dari akun TypeSafe kalian, lalu jalankan:

```bash
npx wrangler secret put TYPESAFE_API_KEY
```

Tempel key-nya saat diminta, lalu tekan Enter. Key ini hanya satu baris, jadi aman ditempel.

### 3.6 Cek Worker

Buka URL ini di browser:

```
https://surfia-api.namakalian.workers.dev/v1/health
```

Hasil yang benar:

```json
{"ok":true,"classifier":false}
```

- `classifier: false` artinya Jev tidak aktif, dan aplikasi memakai filter kata kunci. Ini normal kalau langkah 3.5 dilewati.
- `classifier: true` artinya `TYPESAFE_API_KEY` sudah terpasang.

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
   TYPESAFE_API_KEY=isi-kalau-ada
   ```
3. Jalankan `npm run dev`. Worker berjalan di `http://localhost:8787`.

Perintah lain di `worker/`:

| Perintah | Fungsi |
|---|---|
| `npm test` | Menjalankan unit test. |
| `npm run typecheck` | Cek tipe TypeScript. |
| `npm run build` | Cek tipe, lalu bundling tanpa deploy (hasil di `dist/`). |
| `npx wrangler tail` | Melihat log Worker yang sudah di-deploy secara langsung. |

## 4. Hubungkan aplikasi Android

### 4.1 Isi alamat Worker

Buka **`local.properties`** di root proyek. File ini dibuat otomatis oleh Android Studio dan tidak ikut di-commit. Tambahkan satu baris di paling bawah, dengan URL dari langkah 3.3:

```
surfia.apiUrl=https://surfia-api.namakalian.workers.dev
```

Tanpa garis miring `/` di akhir juga tidak masalah.

Kalau baris ini tidak diisi, aplikasi tetap jalan dengan dua keterbatasan:
- Filter kata kunci dipakai, bukan Jev.
- Tidak ada push notification ke orang tua.

Login dan verifikasi email tetap berjalan, karena keduanya memakai Firebase langsung.

### 4.2 Sync dan jalankan

1. Di Android Studio: **File → Sync Project with Gradle Files**. Langkah ini wajib setiap kali `google-services.json` atau `local.properties` berubah.
2. Siapkan perangkat:
   - **HP sungguhan:** aktifkan *Developer options* dan *USB debugging*, lalu sambungkan lewat USB.
   - **Emulator:** **Tools → Device Manager → + → Create Virtual Device**. Pilih misalnya *Pixel 8*, lalu pilih system image **API 35 atau lebih baru** dengan label **Google Play**. Emulator API 24 yang sudah ada tidak bisa dipakai, karena aplikasi butuh minimal API 29.
3. Pilih perangkatnya di toolbar atas, lalu klik **Run ▶**.

### 4.3 Pastikan aplikasi tidak di mode demo

1. Di aplikasi, **Daftar** dengan email sungguhan.
2. Di console Firebase, buka **Security → Authentication → tab Users**. Email tadi harus muncul di daftar.
3. Buka **Databases & Storage → Firestore → tab Data**. Harus ada koleksi `families` dengan satu dokumen yang ID-nya sama dengan *User UID* di tab Users.

Kalau email tidak muncul di tab Users, aplikasi masih di mode demo. Lihat [Masalah umum](#8-masalah-umum).

## 5. Cara menguji

> **Status saat ini:** baru langkah 1 (daftar, verifikasi email, login) yang tersambung di aplikasi. Langkah 2–4 butuh penyambungan yang belum dikerjakan:
> - layar orang tua dan anak masih membaca data contoh, belum dari Firestore
> - browser anak belum ada di navigasi
> - token FCM belum didaftarkan
> - service notifikasi belum dimasukkan ke `AndroidManifest.xml`
>
> Backend-nya (Worker, aturan Firestore) sudah siap untuk langkah-langkah itu.

1. **Daftar dan verifikasi.** Daftar dengan email kalian. Firebase mengirim link verifikasi; periksa juga folder spam. Ketuk link-nya; halaman Firebase akan menampilkan bahwa email sudah terverifikasi. Kembali ke aplikasi. Aplikasi mengecek otomatis saat dibuka lagi; kalau belum pindah, ketuk **Saya sudah verifikasi**.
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
- **Jev (TypeSafe) adalah satu-satunya yang berbayar.**
  - Biayanya sekitar **US$0,042 per 1 juta input token**; output token gratis (<https://docs.typesafe.ai/models>).
  - Satu halaman (dipotong 12.000 karakter) kira-kira US$0,00015.
  - Supaya tetap **$0**, **jangan set `TYPESAFE_API_KEY`**. Worker akan menjawab 503 untuk klasifikasi, dan aplikasi memakai filter kata kunci offline. Hasilnya kurang akurat, dan **gambar tidak diperiksa**.

## 7. Batasan yang perlu diketahui

- **Waktu CPU Worker.** Paket Free memberi sekitar 10 ms waktu CPU per request. Verifikasi token dan tanda tangan service account sudah dibuat ringan, tapi ini **belum diuji di Cloudflare sungguhan**. Kalau ada request yang gagal dengan "Exceeded CPU limit", lihat `npx wrangler tail`.
- **Screenshot bukti** disimpan sebagai JPEG kecil (maksimal 720 px, di bawah 600 KB) di Firestore `incidentScreenshots`. Firebase Storage memerlukan paket berbayar, jadi tidak dipakai.
- **Push notification** dikirim saat aplikasi anak memanggil `/v1/incidents/{id}/notify` setelah menyimpan insiden. Kalau panggilan itu gagal (misalnya offline), insiden tetap muncul di daftar Notifikasi, hanya tanpa push.
- **Batas email verifikasi.** Firebase membatasi jumlah email verifikasi per jam. Kalau terlalu sering ketuk *Kirim ulang*, tunggu beberapa saat.
- **Belum diuji:** aturan Firestore belum dijalankan di emulator, dan belum ada panggilan sungguhan ke Worker, Firestore REST, maupun FCM.

## 8. Masalah umum

| Gejala | Penyebab dan solusi |
|---|---|
| Aplikasi selalu masuk mode demo | `google-services.json` belum ada, ada di folder yang salah (harus `app/`, bukan root), atau Gradle belum di-sync. |
| Build gagal: *No matching client found for package name* | Package name di console bukan `com.ayomancing.surfia`. Daftarkan ulang aplikasi Android dengan nama yang benar, lalu unduh `google-services.json` yang baru. |
| Klasifikasi selalu memakai kata kunci / tidak ada push | `surfia.apiUrl` belum ada di `local.properties`, atau Gradle belum di-sync. |
| `/v1/health` tidak bisa dibuka | URL salah, atau deploy belum selesai. Jalankan `npm run deploy` lagi dan salin URL dari hasilnya. |
| "Sesi tidak valid" (401) | `FIREBASE_PROJECT_ID` di `wrangler.toml` tidak sama dengan `project_id` di `google-services.json`. Perbaiki, lalu deploy ulang. |
| "Secret GOOGLE_SERVICE_ACCOUNT belum di-set" atau JSON tidak valid | Ulangi langkah 3.4. Pastikan isi file dikirim lewat input, bukan ditempel, supaya semua barisnya terbaca. |
| *Generate new private key* tidak bisa diklik / ditolak | Akun Google dari organisasi (kampus/kantor) kadang melarang pembuatan kunci. Pakai akun Gmail pribadi untuk membuat project. |
| `wrangler login` tidak membuka browser | Salin link yang tampil di terminal ke browser secara manual. |
| Email verifikasi tidak sampai | Cek folder spam. Firebase membatasi jumlah email verifikasi; tunggu sebentar lalu ketuk *Kirim ulang*. |
| Sudah ketuk link, tapi masih diminta verifikasi | Ketuk **Saya sudah verifikasi** sekali lagi, atau keluar lalu masuk lagi. |
| `PERMISSION_DENIED` di Firestore | Belum login, aturan dari `firestore.rules` belum di-*Publish*, atau data tidak sesuai skema. |
| `FAILED_PRECONDITION: The query requires an index` | Index `visits (childId, createdAt)` belum dibuat atau masih *Building*. Pesan error-nya biasanya berisi link langsung untuk membuat index. |
| Notifikasi tidak muncul di HP orang tua | Izin notifikasi ditolak, FCM API (V1) belum aktif (langkah 2.7), emulator tanpa Google Play, atau belum ada dokumen `families/{uid}/devices/{token}` dengan `role: "parent"`. |
