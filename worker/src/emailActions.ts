import type { Env } from "./env";
import { ApiError } from "./errors";
import { RateLimiter } from "./throttle";

/*
 * POST /v1/auth/action: what Surfia's own action page (actionPage.ts) does with the code of a
 * verification or password reset link, in the browser of a device without the app (or where the
 * app sends the link on). Firebase's action page on firebaseapp.com is no longer shown.
 *
 *   { action: "check", oobCode, apiKey }                    → { mode, email }  (doesn't use the code)
 *   { action: "verifyEmail", oobCode, apiKey }              → { email }
 *   { action: "resetPassword", oobCode, apiKey, newPassword } → { email }
 *
 * No ID token: the code is the credential, as on Firebase's page. Identity Toolkit is called with
 * the project's web API key, which Firebase puts in the link itself (not a secret). A dead code is
 * `failed-precondition` with `reason: "invalid-link"`. Limit: 30 calls per IP per 10 minutes.
 */

const perIp = new RateLimiter(30, 600_000);

const IDENTITY_TOOLKIT = "https://identitytoolkit.googleapis.com/v1";
const API_KEY_PATTERN = /^[A-Za-z0-9_-]{20,100}$/;
const MAX_CODE_CHARS = 512;
export const MIN_PASSWORD = 6;
const MAX_PASSWORD = 4096;

export type ActionMode = "verifyEmail" | "resetPassword";

export type ActionRequest =
  | { action: "check"; oobCode: string; apiKey: string }
  | { action: "verifyEmail"; oobCode: string; apiKey: string }
  | { action: "resetPassword"; oobCode: string; apiKey: string; newPassword: string };

export function parseActionRequest(data: unknown): ActionRequest {
  const input = typeof data === "object" && data !== null ? (data as Record<string, unknown>) : {};
  const { action, oobCode, apiKey, newPassword } = input;
  if (typeof oobCode !== "string" || oobCode.length === 0 || oobCode.length > MAX_CODE_CHARS) {
    throw invalidLink();
  }
  if (typeof apiKey !== "string" || !API_KEY_PATTERN.test(apiKey)) throw invalidLink();
  switch (action) {
    case "check":
    case "verifyEmail":
      return { action, oobCode, apiKey };
    case "resetPassword":
      if (typeof newPassword !== "string" || newPassword.length < MIN_PASSWORD) {
        throw new ApiError("invalid-argument", `Kata sandi minimal ${MIN_PASSWORD} karakter.`, { reason: "weak-password" });
      }
      if (newPassword.length > MAX_PASSWORD) {
        throw new ApiError("invalid-argument", "Kata sandi terlalu panjang.", { reason: "weak-password" });
      }
      return { action, oobCode, apiKey, newPassword };
    default:
      throw new ApiError("invalid-argument", "`action` tidak dikenal.");
  }
}

export async function runEmailAction(request: ActionRequest, ip: string | null): Promise<{ mode?: ActionMode; email: string }> {
  if (ip && !perIp.tryAcquire(ip)) {
    throw new ApiError("resource-exhausted", "Terlalu banyak percobaan. Tunggu beberapa menit lalu coba lagi.", { retryAfterSeconds: 600 });
  }
  switch (request.action) {
    case "check": {
      // resetPassword without a new password only reads the code (Firebase's checkActionCode).
      const answer = await identityToolkit(request.apiKey, "accounts:resetPassword", { oobCode: request.oobCode });
      const mode = modeOf(answer.requestType);
      if (!mode) throw invalidLink();
      return { mode, email: stringOr(answer.email) };
    }
    case "verifyEmail": {
      const answer = await identityToolkit(request.apiKey, "accounts:update", { oobCode: request.oobCode });
      return { email: stringOr(answer.email) };
    }
    case "resetPassword": {
      const answer = await identityToolkit(request.apiKey, "accounts:resetPassword", {
        oobCode: request.oobCode,
        newPassword: request.newPassword,
      });
      return { email: stringOr(answer.email) };
    }
  }
}

function modeOf(requestType: unknown): ActionMode | null {
  if (requestType === "VERIFY_EMAIL") return "verifyEmail";
  if (requestType === "PASSWORD_RESET") return "resetPassword";
  return null;
}

function stringOr(value: unknown): string {
  return typeof value === "string" ? value : "";
}

async function identityToolkit(apiKey: string, method: string, body: Record<string, string>): Promise<Record<string, unknown>> {
  let response: Response;
  try {
    response = await fetch(`${IDENTITY_TOOLKIT}/${method}?key=${encodeURIComponent(apiKey)}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  } catch {
    throw new ApiError("unavailable", "Server Firebase tidak bisa dihubungi. Coba lagi sebentar lagi.");
  }
  const answer = (await response.json().catch(() => ({}))) as Record<string, unknown>;
  if (response.ok) return answer;
  throw errorFrom(answer);
}

/** Identity Toolkit's error message (e.g. "WEAK_PASSWORD : Password should be…") → ApiError. */
export function errorFrom(answer: Record<string, unknown>): ApiError {
  const error = answer.error as { message?: unknown } | undefined;
  const message = typeof error?.message === "string" ? error.message : "";
  const code = message.split(/[\s:]/)[0] ?? "";
  switch (code) {
    case "INVALID_OOB_CODE":
    case "EXPIRED_OOB_CODE":
    case "EMAIL_NOT_FOUND":
    case "USER_NOT_FOUND":
      return invalidLink();
    case "WEAK_PASSWORD":
    case "PASSWORD_DOES_NOT_MEET_REQUIREMENTS":
      return new ApiError("invalid-argument", "Kata sandi ini terlalu lemah. Gunakan kombinasi yang lebih sulit ditebak.", { reason: "weak-password" });
    case "USER_DISABLED":
      return new ApiError("permission-denied", "Akun ini dinonaktifkan. Hubungi tim Surfia.");
    case "TOO_MANY_ATTEMPTS_TRY_LATER":
      return new ApiError("resource-exhausted", "Terlalu banyak percobaan. Tunggu beberapa menit lalu coba lagi.", { retryAfterSeconds: 300 });
    default:
      // Not the user's fault (e.g. a bad API key): log the code only, never the request.
      console.warn("Identity Toolkit action failed", code || "unknown");
      return new ApiError("unavailable", "Terjadi gangguan. Coba lagi sebentar lagi.");
  }
}

function invalidLink(): ApiError {
  return new ApiError("failed-precondition", "Link ini sudah dipakai atau kedaluwarsa.", { reason: "invalid-link" });
}
