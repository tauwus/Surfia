import type { Classification } from "./config";
import type { Env } from "./env";
import { ApiError, errorResponse, json } from "./errors";
import { requireCaller } from "./firebaseAuth";
import { classifyImageWithJev, classifyTextWithJev, JevError } from "./jev";
import { notifyIncident } from "./notify";
import { RateLimiter } from "./throttle";
import { parseImageRequest, parseTextRequest } from "./validate";

/*
 * Surfia API on Cloudflare Workers (free plan). Email verification is not here: it uses
 * Firebase Auth's own verification link (free on the Spark plan). Every endpoint needs a Firebase ID token
 * (`Authorization: Bearer <token>`); the uid always comes from that token.
 *
 *   GET  /v1/health                      → { ok, classifier }    (no auth; for setup checks)
 *   POST /v1/classify/text               { text, url? }          → Classification
 *   POST /v1/classify/image              { imageBase64, format, url? } → Classification
 *   POST /v1/incidents/{id}/notify       {}                      → { sent, alreadyNotified }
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

  if (pathname === "/v1/health" && request.method === "GET") {
    return json({ ok: true, classifier: Boolean(env.TYPESAFE_API_KEY) });
  }
  if (request.method !== "POST") throw new ApiError("not-found", "Endpoint tidak ada.");

  const caller = await requireCaller(request, env);
  const body = await readJson(request);

  switch (pathname) {
    case "/v1/classify/text": {
      limit(caller.uid);
      const input = parseTextRequest(body);
      return json(await classify(() => classifyTextWithJev(jevKey(env), input.text, input.url)));
    }
    case "/v1/classify/image": {
      limit(caller.uid);
      const input = parseImageRequest(body);
      return json(await classify(() => classifyImageWithJev(jevKey(env), input.imageBase64, input.format, input.url)));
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

function jevKey(env: Env): string {
  // No key = classification switched off on purpose (keeps the backend at $0); the app then
  // uses its offline keyword filter.
  if (!env.TYPESAFE_API_KEY) throw new ApiError("unavailable", "Klasifikasi Jev tidak diaktifkan.");
  return env.TYPESAFE_API_KEY;
}

/** Runs a Jev call and maps its failures to API errors. Page content is never logged. */
async function classify(call: () => Promise<Classification>): Promise<Classification> {
  try {
    return await call();
  } catch (err) {
    if (err instanceof ApiError || !(err instanceof JevError)) throw err;
    console.warn("Jev failed", err.kind, err.status, err.message);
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
      case "bad_response":
        throw new ApiError("internal", "Klasifikasi gagal.");
    }
  }
}
