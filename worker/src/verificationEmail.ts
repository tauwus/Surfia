import type { Env } from "./env";
import { ApiError } from "./errors";
import type { Caller } from "./firebaseAuth";
import { googleFetch, safeText } from "./google";
import { ACTION_PATH } from "./emailLinks";
import { RateLimiter } from "./throttle";

/*
 * POST /v1/auth/send-verification: Surfia's own verification email, instead of Firebase's
 * template (which can't be edited). Firebase still makes and checks the code; only the email is
 * ours.
 *
 * 1. Identity Toolkit `accounts:sendOobCode` with returnOobLink, through the service account:
 *    Firebase creates the code and sends nothing.
 * 2. The link points to https://<EMAIL_LINK_HOST>/auth/action (emailLinks.ts), which Android App
 *    Links open in the app.
 * 3. Resend (free plan) sends it from EMAIL_FROM.
 *
 * The address always comes from the caller's ID token, never from the request body. Without
 * RESEND_API_KEY, or when Resend rejects the setup, the answer says `fallback: true` and the app
 * sends Firebase's own email instead.
 */

/** Best-effort per isolate: one email per uid per minute, at most five per hour. */
const perMinute = new RateLimiter(1, 60_000);
const perHour = new RateLimiter(5, 3_600_000);

const RESEND_URL = "https://api.resend.com/emails";

export interface SentVerification {
  sent: boolean;
  alreadyVerified: boolean;
  email: string;
}

export async function sendVerificationEmail(env: Env, caller: Caller): Promise<SentVerification> {
  if (!env.RESEND_API_KEY) {
    throw new ApiError("unavailable", "Email Surfia belum diaktifkan.", { fallback: true });
  }
  const email = caller.email;
  if (!email) throw new ApiError("failed-precondition", "Akun ini tidak punya alamat email.");
  if (caller.emailVerified) return { sent: false, alreadyVerified: true, email };
  if (!perMinute.tryAcquire(caller.uid) || !perHour.tryAcquire(caller.uid)) {
    throw new ApiError("resource-exhausted", "Tunggu sebentar sebelum mengirim ulang email.", { retryAfterSeconds: 60 });
  }

  const link = verificationLink(env, await firebaseOobLink(env, "VERIFY_EMAIL", email));
  await sendWithResend(env, {
    to: email,
    subject: "Verifikasi email akun Surfia",
    html: verificationHtml(link, caller.name),
    text: verificationText(link, caller.name),
  });
  return { sent: true, alreadyVerified: false, email };
}

/**
 * Firebase's own link of [requestType] for [email] (its code is what matters), without sending an
 * email. An unknown address throws `not-found`.
 */
export async function firebaseOobLink(env: Env, requestType: "VERIFY_EMAIL" | "PASSWORD_RESET", email: string): Promise<string> {
  const url = `https://identitytoolkit.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/accounts:sendOobCode`;
  const response = await googleFetch(env, url, {
    method: "POST",
    body: JSON.stringify({ requestType, email, returnOobLink: true }),
  });
  if (!response.ok) {
    const text = await safeText(response);
    console.warn("sendOobCode failed", response.status, text);
    if (/TOO_MANY_ATTEMPTS/.test(text)) {
      throw new ApiError("resource-exhausted", "Terlalu banyak permintaan email. Coba lagi nanti.", { retryAfterSeconds: 300 });
    }
    if (/EMAIL_NOT_FOUND|USER_NOT_FOUND/.test(text)) throw new ApiError("not-found", "Akun tidak ditemukan.");
    if (/USER_DISABLED/.test(text)) throw new ApiError("permission-denied", "Akun ini dinonaktifkan.");
    throw new ApiError("unavailable", "Link email tidak bisa dibuat. Coba lagi sebentar lagi.", { fallback: true });
  }
  const body = (await response.json()) as { oobLink?: string };
  // With email enumeration protection, an unknown address gets a 200 without a link.
  if (!body.oobLink) throw new ApiError("not-found", "Akun tidak ditemukan.", { fallback: true });
  return body.oobLink;
}

/** Same code and API key as Firebase's link, on Surfia's own host. */
export function verificationLink(env: Env, firebaseLink: string): string {
  return actionLink(env, firebaseLink, "verifyEmail");
}

/** Firebase's link moved onto https://<EMAIL_LINK_HOST>/auth/action, with [mode]. */
export function actionLink(env: Env, firebaseLink: string, mode: "verifyEmail" | "resetPassword"): string {
  const source = new URL(firebaseLink);
  const oobCode = source.searchParams.get("oobCode");
  if (!oobCode) throw new ApiError("internal", "Link dari Firebase tidak lengkap.", { fallback: true });
  const link = new URL(`https://${env.EMAIL_LINK_HOST}${ACTION_PATH}`);
  link.searchParams.set("mode", mode);
  link.searchParams.set("oobCode", oobCode);
  const apiKey = source.searchParams.get("apiKey");
  if (apiKey) link.searchParams.set("apiKey", apiKey);
  link.searchParams.set("lang", "id");
  return link.toString();
}

export async function sendWithResend(env: Env, mail: { to: string; subject: string; html: string; text: string }): Promise<void> {
  const response = await fetch(RESEND_URL, {
    method: "POST",
    headers: { Authorization: `Bearer ${env.RESEND_API_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({ from: env.EMAIL_FROM, to: [mail.to], subject: mail.subject, html: mail.html, text: mail.text }),
  });
  if (response.ok) return;
  const text = await safeText(response);
  // The address is not logged; Resend's error names the problem (key, domain, quota).
  console.warn("Resend failed", response.status, text);
  if (response.status === 429) {
    throw new ApiError("resource-exhausted", "Kuota email Surfia sedang penuh. Coba lagi nanti.", { retryAfterSeconds: 300, fallback: true });
  }
  // 401/403/422: wrong key or domain not verified yet. Firebase's email still works.
  throw new ApiError("unavailable", "Email Surfia sedang tidak bisa dikirim.", { fallback: true });
}

function greeting(name: string | undefined): string {
  return name ? `Halo ${name},` : "Halo,";
}

export function verificationText(link: string, name?: string): string {
  return [
    greeting(name),
    "",
    "Terima kasih sudah mendaftar di Surfia. Ketuk link berikut untuk memverifikasi email Anda:",
    link,
    "",
    "Link ini bisa dibuka di HP atau komputer mana saja. Setelah email terverifikasi, aplikasi Surfia di HP tempat Anda mendaftar akan lanjut sendiri.",
    "Link hanya bisa dipakai sekali. Kalau Anda tidak merasa mendaftar, abaikan email ini.",
    "",
    "Salam,",
    "Tim Surfia",
  ].join("\n");
}

export function verificationHtml(link: string, name?: string): string {
  const href = escapeHtml(link);
  return `<!doctype html>
<html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Verifikasi email Surfia</title></head>
<body style="margin:0;background:#E2E8F0;font-family:Arial,Helvetica,sans-serif;color:#0F172A">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#E2E8F0;padding:24px 12px">
<tr><td align="center">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#FFFFFF;border-radius:16px;overflow:hidden">
<tr><td style="background:#1E40AF;padding:20px 24px;color:#FFFFFF;font-size:22px;font-weight:bold">Surfia</td></tr>
<tr><td style="padding:24px">
<p style="margin:0 0 12px;font-size:16px">${escapeHtml(greeting(name))}</p>
<p style="margin:0 0 20px;font-size:15px;line-height:1.5">Terima kasih sudah mendaftar di Surfia. Ketuk tombol di bawah untuk memverifikasi email Anda.</p>
<p style="margin:0 0 20px;text-align:center"><a href="${href}" style="display:inline-block;background:#1E40AF;color:#FFFFFF;text-decoration:none;font-weight:bold;font-size:15px;padding:12px 28px;border-radius:10px">Verifikasi email</a></p>
<p style="margin:0 0 12px;font-size:13px;line-height:1.5;color:#64748B">Link ini bisa dibuka di HP atau komputer mana saja. Setelah email terverifikasi, aplikasi Surfia di HP tempat Anda mendaftar akan lanjut sendiri. Link hanya bisa dipakai sekali.</p>
<p style="margin:0 0 12px;font-size:13px;line-height:1.5;color:#64748B">Kalau tombol tidak berfungsi, salin link ini ke browser:<br><a href="${href}" style="color:#1E40AF;word-break:break-all">${href}</a></p>
<p style="margin:0;font-size:13px;line-height:1.5;color:#64748B">Kalau Anda tidak merasa mendaftar, abaikan email ini.</p>
</td></tr>
</table>
</td></tr>
</table>
</body></html>`;
}

export function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);
}
