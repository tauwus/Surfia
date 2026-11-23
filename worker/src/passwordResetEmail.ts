import type { Env } from "./env";
import { ApiError } from "./errors";
import { RateLimiter } from "./throttle";
import { actionLink, escapeHtml, firebaseOobLink, sendWithResend } from "./verificationEmail";

/*
 * POST /v1/auth/send-password-reset { email }: Surfia's own password reset email, like the
 * verification email (verificationEmail.ts). Firebase's own reset email links to firebaseapp.com,
 * and its action URL can't be changed in this project's console.
 *
 * The caller is signed out, so there is no ID token:
 * - The answer is `{ sent: true }` for an unknown or disabled address too, so the endpoint can't
 *   tell anyone which addresses have an account. Only real accounts get an email.
 * - Limits per address (1 a minute, 5 an hour) and per IP (10 an hour), best-effort per isolate.
 * Without RESEND_API_KEY, or when Resend rejects the setup, the answer says `fallback: true` and
 * the app sends Firebase's own email instead.
 */

const perEmailMinute = new RateLimiter(1, 60_000);
const perEmailHour = new RateLimiter(5, 3_600_000);
const perIpHour = new RateLimiter(10, 3_600_000);

const MAX_EMAIL_CHARS = 254;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface SentPasswordReset {
  sent: true;
}

/** `{ email }` → the address, trimmed and lowercased. */
export function parsePasswordResetRequest(data: unknown): string {
  const email = typeof data === "object" && data !== null ? (data as Record<string, unknown>).email : undefined;
  if (typeof email !== "string") throw new ApiError("invalid-argument", "`email` must be a string.");
  const clean = email.trim().toLowerCase();
  if (clean.length > MAX_EMAIL_CHARS || !EMAIL_PATTERN.test(clean)) {
    throw new ApiError("invalid-argument", "Masukkan alamat email yang valid.");
  }
  return clean;
}

export async function sendPasswordResetEmail(env: Env, email: string, ip: string | null): Promise<SentPasswordReset> {
  if (!env.RESEND_API_KEY) {
    throw new ApiError("unavailable", "Email Surfia belum diaktifkan.", { fallback: true });
  }
  if ((ip && !perIpHour.tryAcquire(ip)) || !perEmailMinute.tryAcquire(email) || !perEmailHour.tryAcquire(email)) {
    throw new ApiError("resource-exhausted", "Tunggu sebentar sebelum mengirim ulang email.", { retryAfterSeconds: 60 });
  }

  let firebaseLink: string;
  try {
    firebaseLink = await firebaseOobLink(env, "PASSWORD_RESET", email);
  } catch (err) {
    // No account, or a disabled one: same answer as a sent email, and nothing is sent.
    if (err instanceof ApiError && (err.code === "not-found" || err.code === "permission-denied")) return { sent: true };
    throw err;
  }
  const link = actionLink(env, firebaseLink, "resetPassword");
  await sendWithResend(env, {
    to: email,
    subject: "Atur ulang kata sandi akun Surfia",
    html: passwordResetHtml(link),
    text: passwordResetText(link),
  });
  return { sent: true };
}

export function passwordResetText(link: string): string {
  return [
    "Halo,",
    "",
    "Kami menerima permintaan untuk mengatur ulang kata sandi akun Surfia Anda. Ketuk link berikut untuk membuat kata sandi baru:",
    link,
    "",
    "Link ini bisa dibuka di HP atau komputer mana saja.",
    "Link hanya bisa dipakai sekali dan berlaku 1 jam. Kalau Anda tidak meminta ini, abaikan email ini; kata sandi Anda tidak berubah.",
    "",
    "Salam,",
    "Tim Surfia",
  ].join("\n");
}

export function passwordResetHtml(link: string): string {
  const href = escapeHtml(link);
  return `<!doctype html>
<html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Atur ulang kata sandi Surfia</title></head>
<body style="margin:0;background:#E2E8F0;font-family:Arial,Helvetica,sans-serif;color:#0F172A">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#E2E8F0;padding:24px 12px">
<tr><td align="center">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#FFFFFF;border-radius:16px;overflow:hidden">
<tr><td style="background:#1E40AF;padding:20px 24px;color:#FFFFFF;font-size:22px;font-weight:bold">Surfia</td></tr>
<tr><td style="padding:24px">
<p style="margin:0 0 12px;font-size:16px">Halo,</p>
<p style="margin:0 0 20px;font-size:15px;line-height:1.5">Kami menerima permintaan untuk mengatur ulang kata sandi akun Surfia Anda. Ketuk tombol di bawah untuk membuat kata sandi baru.</p>
<p style="margin:0 0 20px;text-align:center"><a href="${href}" style="display:inline-block;background:#1E40AF;color:#FFFFFF;text-decoration:none;font-weight:bold;font-size:15px;padding:12px 28px;border-radius:10px">Atur ulang kata sandi</a></p>
<p style="margin:0 0 12px;font-size:13px;line-height:1.5;color:#64748B">Link ini bisa dibuka di HP atau komputer mana saja. Link hanya bisa dipakai sekali dan berlaku 1 jam.</p>
<p style="margin:0 0 12px;font-size:13px;line-height:1.5;color:#64748B">Kalau tombol tidak berfungsi, salin link ini ke browser:<br><a href="${href}" style="color:#1E40AF;word-break:break-all">${href}</a></p>
<p style="margin:0;font-size:13px;line-height:1.5;color:#64748B">Kalau Anda tidak meminta ini, abaikan email ini; kata sandi Anda tidak berubah.</p>
</td></tr>
</table>
</td></tr>
</table>
</body></html>`;
}
