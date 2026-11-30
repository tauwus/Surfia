import type { Classification } from "./config";
import type { Env } from "./env";
import { actionPage, WEB_ACTION_PATH } from "./actionPage";
import { parseActionRequest, runEmailAction } from "./emailActions";
import { ACTION_PATH, ASSET_LINKS_PATH, assetLinks } from "./emailLinks";
import { ApiError, errorResponse, json } from "./errors";
import { requireCaller } from "./firebaseAuth";
import {
  classifyDomainWithDeepSeek,
  classifyImageWithDeepSeek,
  classifyTextWithDeepSeek,
  type DeepSeekConfig,
  DeepSeekError,
  DEFAULT_DEEPSEEK_MODEL,
} from "./deepseek";
import { notifyIncident } from "./notify";
import { parsePasswordResetRequest, sendPasswordResetEmail } from "./passwordResetEmail";
import { RateLimiter } from "./throttle";
import { parseDomainRequest, parseImageRequest, parseTextRequest } from "./validate";
import { sendVerificationEmail } from "./verificationEmail";

/*
 * Surfia API on Cloudflare Workers (free plan). Firebase Auth makes and checks the email
 * verification codes; this Worker sends Surfia's own email for them through Resend
 * (verificationEmail.ts, passwordResetEmail.ts) and hosts the link (emailLinks.ts). The /v1 POST
 * endpoints need a Firebase ID token (`Authorization: Bearer <token>`), except the password reset
 * of a signed-out user; the uid and email always come from the token.
 *
 *   GET  /v1/health                      → { ok, classifier, model } (no auth; for setup checks)
 *   GET  /auth/action?mode&oobCode…      → Surfia's verify / reset page (actionPage.ts); other modes
 *                                          302 to Firebase's action page (no auth; email links)
 *   GET  /auth/web?…                     → the same page on a path App Links don't open in the app
 *   POST /v1/auth/action                 { action, oobCode, apiKey, newPassword? } (no auth; the page)
 *   GET  /.well-known/assetlinks.json    → Android App Links statement (no auth)
 *   POST /v1/auth/send-verification      {}                      → { sent, alreadyVerified, email }
 *   POST /v1/auth/send-password-reset    { email }               → { sent } (no auth; signed out)
 *   POST /v1/classify/text              { text, url? }          → Classification
 *   POST /v1/classify/image              { imageBase64, format, url?, context? } → Classification
 *   POST /v1/classify/domain             { domain }              → Classification (by name only)
 *   POST /v1/incidents/{id}/notify       {}                      → { sent, alreadyNotified }
 *
 * Classification is done by a DeepSeek LLM (deepseek.ts).
 *
 * Errors: `{ error: { code, message, details } }` with codes from errors.ts.
 */

/** Per isolate, best-effort (isolates come and go): 60 classifications per uid per minute. */
const classifyLimiter = new RateLimiter(60, 60_000);

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    try {
      return await route(request, env);
    } catch (err) {
      if (err instanceof ApiError) return errorResponse(err);
      console.error("Unhandled error", err instanceof Error ? err.stack : String(err));
      return errorResponse(new ApiError("internal", "Terjadi kesalahan di server."));
    }
  },
} satisfies ExportedHandler<Env>;

async function route(request: Request, env: Env): Promise<Response> {
  const { pathname } = new URL(request.url);

  if (request.method === "GET") {
    if (pathname === "/v1/health") {
      return json({ ok: true, classifier: Boolean(env.DEEPSEEK_API_KEY), model: env.DEEPSEEK_MODEL?.trim() || DEFAULT_DEEPSEEK_MODEL });
    }
    if (pathname === ASSET_LINKS_PATH) return assetLinks(env);
    if (pathname === ACTION_PATH || pathname === WEB_ACTION_PATH) return actionPage(new URL(request.url), env);
  }
  if (request.method !== "POST") throw new ApiError("not-found", "Endpoint tidak ada.");

  if (pathname === "/v1/auth/action") {
    const action = parseActionRequest(await readJson(request));
    return json(await runEmailAction(action, request.headers.get("CF-Connecting-IP")));
  }
  if (pathname === "/v1/auth/send-password-reset") {
    const email = parsePasswordResetRequest(await readJson(request));
    return json(await sendPasswordResetEmail(env, email, request.headers.get("CF-Connecting-IP")));
  }

  const caller = await requireCaller(request, env);
  const body = await readJson(request);

  switch (pathname) {
    case "/v1/classify/text": {
      limit(caller.uid);
      const input = parseTextRequest(body);
      return json(await classify(() => classifyTextWithDeepSeek(deepseek(env), input.text, input.url)));
    }
    case "/v1/classify/domain": {
      limit(caller.uid);
      const input = parseDomainRequest(body);
      return json(await classify(() => classifyDomainWithDeepSeek(deepseek(env), input.domain)));
    }
    case "/v1/auth/send-verification":
      return json(await sendVerificationEmail(env, caller));
    case "/v1/classify/image": {
      limit(caller.uid);
      const input = parseImageRequest(body);
      return json(await classify(() => classifyImageWithDeepSeek(deepseek(env), input.imageBase64, input.format, input.url, input.context)));
    }
  }

  const notify = /^\/v1\/incidents\/([^/]+)\/notify$/.exec(pathname);
  if (notify?.[1]) return json(await notifyIncident(env, caller, decodeURIComponent(notify[1])));

  throw new ApiError("not-found", "Endpoint tidak ada.");
}

async function readJson(request: Request): Promise<unknown> {
  const text = await request.text();
  if (!text) return {};
  try {
    return JSON.parse(text) as unknown;
  } catch {
    throw new ApiError("invalid-argument", "Body harus JSON.");
  }
}

function limit(uid: string): void {
  if (!classifyLimiter.tryAcquire(uid)) {
    throw new ApiError("resource-exhausted", "Terlalu banyak permintaan klasifikasi.", { retryAfterSeconds: 60 });
  }
}

function deepseek(env: Env): DeepSeekConfig {
  // No key = classification switched off on purpose; the app then uses its offline keyword filter.
  if (!env.DEEPSEEK_API_KEY) throw new ApiError("unavailable", "Klasifikasi AI tidak diaktifkan.");
  return { apiKey: env.DEEPSEEK_API_KEY, model: env.DEEPSEEK_MODEL };
}

/** Runs a DeepSeek call and maps its failures to API errors. Page content is never logged. */
async function classify(call: () => Promise<Classification>): Promise<Classification> {
  try {
    return await call();
  } catch (err) {
    if (err instanceof ApiError || !(err instanceof DeepSeekError)) throw err;
    // The message holds DeepSeek's error detail (status, reason), never the content sent.
    console.warn("DeepSeek failed", err.kind, err.status, err.message);
    switch (err.kind) {
      case "timeout":
        throw new ApiError("deadline-exceeded", "Klasifikasi terlalu lama.");
      case "rate_limited":
        throw new ApiError("resource-exhausted", "Klasifikasi sedang dibatasi; coba lagi nanti.");
      case "network":
      case "overloaded":
      case "server":
        throw new ApiError("unavailable", "Klasifikasi sedang tidak tersedia.");
      case "bad_request":
        throw new ApiError("invalid-argument", "Klasifikasi menolak input.");
      case "auth":
      case "billing":
      case "config":
      case "refused":
      case "empty_answer":
      case "bad_response":
        throw new ApiError("internal", "Klasifikasi gagal.");
    }
  }
}
