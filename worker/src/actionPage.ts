import type { Env } from "./env";
import { forwardEmailAction } from "./emailLinks";
import { MIN_PASSWORD } from "./emailActions";

/*
 * Surfia's own page for the links in its emails, instead of Firebase's page on firebaseapp.com:
 *
 *   GET /auth/action?mode=verifyEmail|resetPassword&oobCode&apiKey  (the link in the email)
 *   GET /auth/web?…                                                 (same page; the app sends a link
 *                                                                    here when this device isn't the
 *                                                                    one in the process. App Links
 *                                                                    don't claim this path, so the
 *                                                                    browser opens it, not the app.)
 *
 * Other modes (email change, recovery) still go to Firebase's page (emailLinks.ts).
 *
 * GET never uses the code: mail scanners open links before the user does. The page checks the
 * link, then waits for a tap (verify) or the new password (reset), and calls POST /v1/auth/action
 * (emailActions.ts) on the same origin. Everything is inline (no external requests), under a
 * nonce CSP, not cached, with no referrer (the URL holds the code).
 */

export const WEB_ACTION_PATH = "/auth/web";

const PAGE_MODES = new Set(["verifyEmail", "resetPassword"]);

export function actionPage(url: URL, env: Env): Response {
  const mode = url.searchParams.get("mode") ?? "";
  if (!PAGE_MODES.has(mode)) return forwardEmailAction(url, env);
  const nonce = crypto.randomUUID().replace(/-/g, "");
  return new Response(pageHtml(nonce), {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "X-Content-Type-Options": "nosniff",
      "X-Frame-Options": "DENY",
      "X-Robots-Tag": "noindex, nofollow",
      "Content-Security-Policy": [
        "default-src 'none'",
        `script-src 'nonce-${nonce}'`,
        `style-src 'nonce-${nonce}'`,
        "img-src data:",
        "connect-src 'self'",
        "form-action 'none'",
        "base-uri 'none'",
        "frame-ancestors 'none'",
      ].join("; "),
    },
  });
}

const SHIELD_PATH =
  "M36.4656 7.31719C36.0063 7.10938 35.5141 7 35 7C34.4859 7 33.9938 7.10938 33.5344 7.31719L12.9391 16.0563C10.5328 17.0734 8.73906 19.4469 8.75 22.3125C8.80469 33.1625 13.2672 53.0141 32.1125 62.0375C33.9391 62.9125 36.0609 62.9125 37.8875 62.0375C56.7438 53.0141 61.2063 33.1625 61.25 22.3125C61.2609 19.4469 59.4672 17.0734 57.0609 16.0563L36.4656 7.31719ZM34.3 27.0703L35 28L35.7 27.0703C36.9141 25.4516 38.8172 24.5 40.8297 24.5C44.3734 24.5 47.25 27.3766 47.25 30.9203V31.5C47.25 36.8703 40.0531 42.2297 36.6953 44.4391C35.6563 45.1172 34.3438 45.1172 33.3156 44.4391C29.9578 42.2297 22.7609 36.8594 22.7609 31.5V30.9203C22.7609 27.3766 25.6375 24.5 29.1812 24.5C31.2047 24.5 33.1078 25.4516 34.3109 27.0703H34.3Z";

const EYE = `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5C6.5 5 2.7 9.1 1.5 12c1.2 2.9 5 7 10.5 7s9.3-4.1 10.5-7C21.3 9.1 17.5 5 12 5Zm0 11.5A4.5 4.5 0 1 1 12 7.5a4.5 4.5 0 0 1 0 9Zm0-7a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5Z"/></svg>`;

function pageHtml(nonce: string): string {
  return `<!doctype html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="robots" content="noindex,nofollow">
<meta name="referrer" content="no-referrer">
<meta name="theme-color" content="#BFDBFE">
<title>Surfia</title>
<style nonce="${nonce}">
:root{--primary:#1E40AF;--primary-dark:#1E3A8A;--bg:#BFDBFE;--deco:#CEE4FF;--card:#FFFFFF;--cic:#F1F5F9;--stroke:#AEB8C5;
--text:#0F172A;--strong:#404040;--muted:#737373;--ok:#10B981;--ok-bg:#D1FAE5;--bad:#EF4444;--bad-bg:#FFE4E6;--bad-text:#A42828;
--warn-bg:#FEF3C7;--warn-text:#915F0A;color-scheme:light}
*{box-sizing:border-box}
html,body{margin:0;min-height:100%}
body{background:var(--bg);color:var(--text);font-family:Arimo,Arial,"Helvetica Neue",Helvetica,sans-serif;-webkit-font-smoothing:antialiased;
min-height:100vh;min-height:100dvh;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:24px 16px;position:relative;overflow-x:hidden}
body::before,body::after{content:"";position:fixed;border-radius:50%;background:var(--deco);z-index:0;pointer-events:none}
body::before{width:420px;height:420px;top:-160px;left:-140px}
body::after{width:380px;height:380px;bottom:-170px;right:-120px}
main{position:relative;z-index:1;width:100%;max-width:420px}
.card{background:var(--card);border-radius:20px;padding:40px 22px 32px;box-shadow:0 10px 30px rgba(30,64,175,.12)}
section{display:none;flex-direction:column;animation:fade .25s ease}
section.on{display:flex}
@keyframes fade{from{opacity:0;transform:translateY(4px)}to{opacity:1;transform:none}}
.logo{width:64px;height:64px;margin:0 auto 20px;display:block}
.logo path{fill:var(--primary)}
.badge{width:64px;height:64px;margin:0 auto 20px;border-radius:50%;display:flex;align-items:center;justify-content:center}
.badge svg{width:34px;height:34px}
.badge.ok{background:var(--ok-bg)}.badge.ok path{fill:var(--ok)}
.badge.bad{background:var(--bad-bg)}.badge.bad path{fill:var(--bad)}
h1{margin:0;font-size:22px;line-height:1.3;font-weight:700;text-align:center;color:#000}
.sub{margin:8px 0 0;font-size:14px;line-height:1.5;color:var(--muted);text-align:center}
.pill{margin:12px 0 0;background:var(--cic);border-radius:10px;padding:10px 12px;color:var(--primary);font-size:15px;text-align:center;word-break:break-all;font-weight:700}
.pill:empty{display:none}
.field{margin-top:16px}
.field label{display:block;font-size:13px;color:var(--strong);margin:0 0 6px}
.input{position:relative}
.input input{width:100%;height:48px;border:1px solid var(--stroke);border-radius:10px;padding:0 48px 0 14px;font:inherit;font-size:15px;color:var(--text);background:#fff;outline:none;transition:border-color .15s,box-shadow .15s}
.input input.plain{padding-right:14px}
.input input:focus{border-color:var(--primary);box-shadow:0 0 0 3px rgba(30,64,175,.15)}
.input input[aria-invalid="true"]{border-color:var(--bad)}
.eye{position:absolute;top:0;right:0;width:48px;height:48px;border:0;background:none;cursor:pointer;display:flex;align-items:center;justify-content:center;border-radius:10px}
.eye svg{width:22px;height:22px}.eye path{fill:#94A3B8}.eye[aria-pressed="true"] path{fill:var(--primary)}
.eye:focus-visible{outline:2px solid var(--primary);outline-offset:-2px}
.rules{list-style:none;margin:12px 0 0;padding:0;font-size:13px;color:var(--muted)}
.rules li{display:flex;align-items:center;gap:8px;margin-top:6px}
.rules li::before{content:"";width:16px;height:16px;border-radius:50%;border:1.5px solid var(--stroke);flex:none;transition:all .15s}
.rules li.met{color:#047857}
.rules li.met::before{border-color:var(--ok);background:var(--ok) url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16'%3E%3Cpath d='M6.5 11.2 3.3 8l1-1 2.2 2.2 5.2-5.2 1 1z' fill='%23fff'/%3E%3C/svg%3E") center/14px no-repeat}
.btn{margin-top:24px;height:50px;width:100%;border:0;border-radius:10px;background:var(--primary);color:#fff;font:inherit;font-size:16px;font-weight:700;cursor:pointer;display:flex;align-items:center;justify-content:center;gap:10px;transition:background .15s,opacity .15s}
.btn:hover{background:var(--primary-dark)}
.btn:focus-visible{outline:3px solid rgba(30,64,175,.35);outline-offset:2px}
.btn:disabled{opacity:.5;cursor:not-allowed;background:var(--primary)}
.btn.busy{opacity:.85;cursor:progress}
.spin{width:20px;height:20px;border-radius:50%;border:3px solid rgba(255,255,255,.35);border-top-color:#fff;animation:spin .8s linear infinite;display:none}
.btn.busy .spin{display:block}
.loader{width:36px;height:36px;margin:8px auto 16px;border-radius:50%;border:3px solid var(--deco);border-top-color:var(--primary);animation:spin .8s linear infinite}
@keyframes spin{to{transform:rotate(360deg)}}
.alert{margin-top:16px;border-radius:10px;padding:10px 12px;font-size:13px;line-height:1.5;display:none}
.alert.on{display:block}
.alert.bad{background:var(--bad-bg);color:var(--bad-text)}
.note{margin-top:20px;background:var(--cic);border-radius:12px;padding:12px 14px;font-size:13px;line-height:1.55;color:var(--strong)}
.note b{color:var(--text)}
.divider{height:1px;background:#E2E8F0;margin:24px 0 4px}
.small{font-size:13px;color:var(--muted);text-align:center;margin:12px 0 0;line-height:1.5}
footer{position:relative;z-index:1;margin-top:20px;font-size:12px;color:#475569;text-align:center}
.sr{position:absolute;width:1px;height:1px;overflow:hidden;clip:rect(0 0 0 0);white-space:nowrap}
@media (prefers-reduced-motion:reduce){*{animation:none!important;transition:none!important}}
@media (min-width:480px){.card{padding:44px 32px 36px}}
</style>
</head>
<body>
<main>
<div class="card">

<section id="loading" class="on" aria-busy="true">
<div class="loader" role="status" aria-label="Memeriksa link"></div>
<p class="sub">Memeriksa link…</p>
</section>

<section id="verify">
<svg class="logo" viewBox="0 0 70 70" aria-hidden="true"><path d="${SHIELD_PATH}"/></svg>
<h1>Verifikasi Email</h1>
<p class="sub">Ketuk tombol di bawah untuk memastikan email ini milik Anda.</p>
<p class="pill" data-email></p>
<div class="alert bad" role="alert" data-error></div>
<button class="btn" type="button" id="verify-btn"><span class="spin" aria-hidden="true"></span><span data-label>Verifikasi Email</span></button>
</section>

<section id="verify-done">
<div class="badge ok"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9.6 16.6 5 12l1.4-1.4 3.2 3.2 8-8L19 7.2z"/></svg></div>
<h1>Email Terverifikasi</h1>
<p class="sub">Email ini sekarang sudah terverifikasi.</p>
<p class="pill" data-email></p>
<div class="note"><b>Sedang mendaftar di aplikasi Surfia?</b> Kembali saja ke HP tempat Anda mendaftar. Aplikasinya akan lanjut sendiri dalam beberapa detik. Halaman ini boleh ditutup.</div>
</section>

<section id="reset">
<svg class="logo" viewBox="0 0 70 70" aria-hidden="true"><path d="${SHIELD_PATH}"/></svg>
<h1>Buat Kata Sandi Baru</h1>
<p class="sub">Untuk akun</p>
<p class="pill" data-email></p>
<form id="reset-form" novalidate>
<input class="sr" type="email" name="username" autocomplete="username" tabindex="-1" aria-hidden="true" data-username>
<div class="field">
<label for="pw">Kata Sandi Baru</label>
<div class="input"><input id="pw" type="password" autocomplete="new-password" minlength="${MIN_PASSWORD}" required>
<button class="eye" type="button" aria-label="Tampilkan kata sandi" aria-pressed="false" data-eye="pw">${EYE}</button></div>
</div>
<div class="field">
<label for="pw2">Konfirmasi Kata Sandi Baru</label>
<div class="input"><input id="pw2" type="password" autocomplete="new-password" required>
<button class="eye" type="button" aria-label="Tampilkan kata sandi" aria-pressed="false" data-eye="pw2">${EYE}</button></div>
</div>
<ul class="rules" aria-live="polite">
<li id="rule-len">Minimal ${MIN_PASSWORD} karakter</li>
<li id="rule-same">Kedua kata sandi sama</li>
</ul>
<div class="alert bad" role="alert" data-error></div>
<button class="btn" type="submit" id="reset-btn" disabled><span class="spin" aria-hidden="true"></span><span data-label>Simpan Kata Sandi</span></button>
</form>
</section>

<section id="reset-done">
<div class="badge ok"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9.6 16.6 5 12l1.4-1.4 3.2 3.2 8-8L19 7.2z"/></svg></div>
<h1>Kata Sandi Diperbarui</h1>
<p class="sub">Silakan masuk di aplikasi Surfia dengan kata sandi baru Anda.</p>
<p class="pill" data-email></p>
<p class="small">Halaman ini boleh ditutup.</p>
</section>

<section id="invalid">
<div class="badge bad"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M11 7h2v7h-2zm0 9h2v2h-2zM12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z"/></svg></div>
<h1>Link Tidak Berlaku</h1>
<p class="sub" id="invalid-text"></p>
<div id="new-link">
<div class="divider"></div>
<form id="new-link-form" novalidate>
<div class="field">
<label for="email">Email akun Surfia</label>
<div class="input"><input id="email" class="plain" type="email" autocomplete="email" inputmode="email" placeholder="nama@contoh.com" required></div>
</div>
<div class="alert bad" role="alert" data-error></div>
<button class="btn" type="submit" id="new-link-btn"><span class="spin" aria-hidden="true"></span><span data-label>Kirim Link Baru</span></button>
</form>
</div>
</section>

<section id="sent">
<div class="badge ok"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm0 4-8 5-8-5V6l8 5 8-5z"/></svg></div>
<h1>Cek Email Anda</h1>
<p class="sub">Kalau email ini terdaftar di Surfia, link atur ulang kata sandi yang baru sudah dikirim ke:</p>
<p class="pill" data-email></p>
<p class="small">Belum masuk? Cek folder spam atau promosi. Link berlaku 1 jam.</p>
</section>

<section id="failed">
<div class="badge bad"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M11 7h2v7h-2zm0 9h2v2h-2zM12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z"/></svg></div>
<h1>Terjadi Gangguan</h1>
<p class="sub" id="failed-text">Halaman ini tidak bisa memeriksa link Anda.</p>
<button class="btn" type="button" id="retry-btn"><span data-label>Coba Lagi</span></button>
</section>

<noscript><p class="sub">Aktifkan JavaScript di browser Anda untuk melanjutkan.</p></noscript>
</div>
</main>
<footer>Surfia · Perlindungan internet untuk keluarga</footer>

<script nonce="${nonce}">
(function () {
  "use strict";
  var MIN = ${MIN_PASSWORD};
  var q = new URLSearchParams(location.search);
  var mode = q.get("mode"), code = q.get("oobCode") || "", key = q.get("apiKey") || "";
  var email = "";
  var $ = function (id) { return document.getElementById(id); };

  function show(id) {
    var all = document.querySelectorAll("section");
    for (var i = 0; i < all.length; i++) all[i].classList.toggle("on", all[i].id === id);
    var pills = document.querySelectorAll("[data-email]");
    for (var j = 0; j < pills.length; j++) pills[j].textContent = email;
    var focus = $(id).querySelector("input:not([tabindex='-1']),button");
    if (focus && id !== "loading") setTimeout(function () { focus.focus({ preventScroll: true }); }, 50);
  }
  function busy(btn, on, label) {
    btn.classList.toggle("busy", on);
    btn.disabled = on;
    btn.setAttribute("aria-busy", on ? "true" : "false");
    if (label) btn.querySelector("[data-label]").textContent = label;
  }
  function say(section, text) {
    var box = $(section).querySelector("[data-error]");
    box.textContent = text || "";
    box.classList.toggle("on", Boolean(text));
  }
  function call(path, body) {
    return fetch(path, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), credentials: "omit", referrerPolicy: "no-referrer" })
      .then(function (r) {
        return r.json().catch(function () { return {}; }).then(function (data) {
          if (r.ok) return data;
          var e = (data && data.error) || {};
          var err = new Error(e.message || "Terjadi gangguan. Coba lagi sebentar lagi.");
          err.reason = (e.details && e.details.reason) || e.code;
          throw err;
        });
      }, function () {
        var err = new Error("Tidak ada koneksi internet. Periksa koneksi Anda lalu coba lagi.");
        err.reason = "network";
        throw err;
      });
  }
  function invalid() {
    $("invalid-text").textContent = mode === "resetPassword"
      ? "Link atur ulang kata sandi ini sudah dipakai atau kedaluwarsa (link hanya berlaku 1 jam). Masukkan email akun Anda untuk menerima link baru."
      : "Link verifikasi ini sudah dipakai atau kedaluwarsa. Kalau email Anda sudah terverifikasi, Anda tidak perlu melakukan apa-apa lagi. Kalau belum, ketuk Kirim Ulang di layar Verifikasi Email aplikasi Surfia untuk menerima link baru.";
    $("new-link").hidden = mode !== "resetPassword";
    show("invalid");
  }
  function failed(err) {
    $("failed-text").textContent = err.message;
    show("failed");
  }

  function check() {
    show("loading");
    if (!code || (mode !== "verifyEmail" && mode !== "resetPassword")) return invalid();
    call("/v1/auth/action", { action: "check", oobCode: code, apiKey: key }).then(function (data) {
      if (data.mode !== mode) return invalid();
      email = data.email || "";
      var u = document.querySelector("[data-username]");
      if (u) u.value = email;
      show(mode === "verifyEmail" ? "verify" : "reset");
    }, function (err) {
      if (err.reason === "invalid-link") invalid(); else failed(err);
    });
  }

  // Verify: only on a tap, never on load (mail scanners open links too).
  $("verify-btn").addEventListener("click", function () {
    var btn = this;
    say("verify", "");
    busy(btn, true, "Memverifikasi…");
    call("/v1/auth/action", { action: "verifyEmail", oobCode: code, apiKey: key }).then(function (data) {
      if (data.email) email = data.email;
      show("verify-done");
    }, function (err) {
      busy(btn, false, "Verifikasi Email");
      if (err.reason === "invalid-link") invalid(); else say("verify", err.message);
    });
  });

  // Reset form.
  var pw = $("pw"), pw2 = $("pw2"), saveBtn = $("reset-btn");
  function rules() {
    var longEnough = pw.value.length >= MIN;
    var same = pw2.value.length > 0 && pw.value === pw2.value;
    $("rule-len").classList.toggle("met", longEnough);
    $("rule-same").classList.toggle("met", same);
    pw2.setAttribute("aria-invalid", pw2.value.length > 0 && pw.value.indexOf(pw2.value) !== 0 ? "true" : "false");
    if (!saveBtn.classList.contains("busy")) saveBtn.disabled = !(longEnough && same);
    return longEnough && same;
  }
  pw.addEventListener("input", function () { say("reset", ""); rules(); });
  pw2.addEventListener("input", function () { say("reset", ""); rules(); });
  var eyes = document.querySelectorAll("[data-eye]");
  for (var i = 0; i < eyes.length; i++) {
    eyes[i].addEventListener("click", function () {
      var input = $(this.getAttribute("data-eye"));
      var visible = input.type === "password";
      input.type = visible ? "text" : "password";
      this.setAttribute("aria-pressed", visible ? "true" : "false");
      this.setAttribute("aria-label", visible ? "Sembunyikan kata sandi" : "Tampilkan kata sandi");
    });
  }
  $("reset-form").addEventListener("submit", function (e) {
    e.preventDefault();
    if (!rules()) {
      say("reset", pw.value.length < MIN ? "Kata sandi minimal " + MIN + " karakter." : "Konfirmasi kata sandi belum sama.");
      return;
    }
    say("reset", "");
    busy(saveBtn, true, "Menyimpan…");
    pw.disabled = pw2.disabled = true;
    call("/v1/auth/action", { action: "resetPassword", oobCode: code, apiKey: key, newPassword: pw.value }).then(function (data) {
      if (data.email) email = data.email;
      pw.value = pw2.value = "";
      show("reset-done");
    }, function (err) {
      pw.disabled = pw2.disabled = false;
      busy(saveBtn, false, "Simpan Kata Sandi");
      rules();
      if (err.reason === "invalid-link") invalid(); else say("reset", err.message);
    });
  });

  // A new reset link, from a dead one.
  $("new-link-form").addEventListener("submit", function (e) {
    e.preventDefault();
    var input = $("email"), btn = $("new-link-btn");
    var value = input.value.trim();
    if (!/^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(value)) {
      input.setAttribute("aria-invalid", "true");
      say("invalid", "Masukkan alamat email yang valid.");
      return;
    }
    input.setAttribute("aria-invalid", "false");
    say("invalid", "");
    busy(btn, true, "Mengirim…");
    call("/v1/auth/send-password-reset", { email: value }).then(function () {
      email = value;
      show("sent");
    }, function (err) {
      busy(btn, false, "Kirim Link Baru");
      say("invalid", err.reason === "resource-exhausted" ? "Tunggu sebentar sebelum meminta link lagi." : err.message);
    });
  });

  $("retry-btn").addEventListener("click", check);
  check();
})();
</script>
</body>
</html>`;
}
