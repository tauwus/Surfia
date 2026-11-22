import { createRemoteJWKSet, jwtVerify } from "jose";
import type { Env } from "./env";
import { ApiError } from "./errors";

/*
 * Verifies the Firebase ID token the app sends as `Authorization: Bearer <token>`.
 * Per Firebase's "verify ID tokens using a third-party JWT library" rules: RS256, signed by a
 * securetoken@system key, aud = project id, iss = https://securetoken.google.com/<project id>,
 * not expired, sub (the uid) non-empty, auth_time in the past.
 */

const SECURETOKEN_JWKS = createRemoteJWKSet(
  new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"),
);

export interface Caller {
  uid: string;
  /** From the token's claims (signed by Google), never from the request body. */
  email?: string;
  emailVerified: boolean;
  name?: string;
}

export async function requireCaller(request: Request, env: Env): Promise<Caller> {
  const header = request.headers.get("Authorization") ?? "";
  const match = /^Bearer\s+(\S+)$/i.exec(header);
  if (!match?.[1]) throw new ApiError("unauthenticated", "Masuk terlebih dahulu.");
  const projectId = env.FIREBASE_PROJECT_ID;
  try {
    const { payload } = await jwtVerify(match[1], SECURETOKEN_JWKS, {
      algorithms: ["RS256"],
      issuer: `https://securetoken.google.com/${projectId}`,
      audience: projectId,
    });
    const uid = payload.sub;
    const authTime = payload.auth_time;
    if (!uid || (typeof authTime === "number" && authTime * 1000 > Date.now() + 60_000)) {
      throw new Error("bad sub or auth_time");
    }
    return {
      uid,
      email: typeof payload.email === "string" ? payload.email : undefined,
      emailVerified: payload.email_verified === true,
      name: typeof payload.name === "string" && payload.name.trim() ? payload.name.trim().slice(0, 80) : undefined,
    };
  } catch {
    throw new ApiError("unauthenticated", "Sesi tidak valid. Silakan masuk lagi.");
  }
}
