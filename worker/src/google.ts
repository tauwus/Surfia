import { importPKCS8, SignJWT } from "jose";
import type { Env } from "./env";
import { ApiError } from "./errors";

/*
 * Google REST APIs with a service-account access token (firebase-admin doesn't run on Workers):
 * Firestore and FCM HTTP v1. All of them work on the
 * free Spark plan.
 */

const TOKEN_URL = "https://oauth2.googleapis.com/token";
/** cloud-platform covers Firestore; FCM v1 asks for firebase.messaging. */
const SCOPES = [
  "https://www.googleapis.com/auth/cloud-platform",
  "https://www.googleapis.com/auth/firebase.messaging",
].join(" ");

interface ServiceAccount {
  client_email: string;
  private_key: string;
  private_key_id?: string;
}

/** Per isolate; Google tokens last an hour, refreshed 5 minutes early. */
let cachedToken: { value: string; expiresAt: number } | undefined;

export async function accessToken(env: Env): Promise<string> {
  if (cachedToken && cachedToken.expiresAt > Date.now() + 5 * 60_000) return cachedToken.value;
  const account = serviceAccount(env);
  const key = await importPKCS8(account.private_key, "RS256");
  const assertion = await new SignJWT({ scope: SCOPES })
    .setProtectedHeader({ alg: "RS256", typ: "JWT", ...(account.private_key_id ? { kid: account.private_key_id } : {}) })
    .setIssuer(account.client_email)
    .setSubject(account.client_email)
    .setAudience(TOKEN_URL)
    .setIssuedAt()
    .setExpirationTime("1h")
    .sign(key);
  const response = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!response.ok) {
    console.error("Service-account token exchange failed", response.status, await safeText(response));
    throw new ApiError("internal", "Server belum dikonfigurasi dengan benar.");
  }
  const body = (await response.json()) as { access_token: string; expires_in: number };
  cachedToken = { value: body.access_token, expiresAt: Date.now() + body.expires_in * 1000 };
  return body.access_token;
}

function serviceAccount(env: Env): ServiceAccount {
  try {
    const parsed = JSON.parse(env.GOOGLE_SERVICE_ACCOUNT ?? "") as Partial<ServiceAccount>;
    if (parsed.client_email && parsed.private_key) return parsed as ServiceAccount;
  } catch {
    // fall through
  }
  throw new ApiError("failed-precondition", "Secret GOOGLE_SERVICE_ACCOUNT belum di-set di Worker.");
}

export async function googleFetch(env: Env, url: string, init: RequestInit = {}): Promise<Response> {
  const token = await accessToken(env);
  const headers = new Headers(init.headers);
  headers.set("Authorization", `Bearer ${token}`);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  return fetch(url, { ...init, headers });
}

export async function safeText(response: Response): Promise<string> {
  try {
    return (await response.text()).slice(0, 500);
  } catch {
    return "";
  }
}

// Firestore ------------------------------------------------------------------------------------

export interface FirestoreDoc {
  name: string;
  fields?: Record<string, FirestoreValue>;
  updateTime?: string;
}

export type FirestoreValue =
  | { stringValue: string }
  | { booleanValue: boolean }
  | { integerValue: string }
  | { doubleValue: number }
  | { timestampValue: string }
  | { nullValue: null }
  | Record<string, unknown>;

function documentsUrl(env: Env, path: string): string {
  const encoded = path.split("/").map(encodeURIComponent).join("/");
  return `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/${encoded}`;
}

/** The document at [path], or null when it doesn't exist. */
export async function getDocument(env: Env, path: string): Promise<FirestoreDoc | null> {
  const response = await googleFetch(env, documentsUrl(env, path));
  if (response.status === 404) return null;
  if (!response.ok) throw upstream("Firestore get", response.status, await safeText(response));
  return (await response.json()) as FirestoreDoc;
}

/** Up to 300 documents of a (small) collection. */
export async function listDocuments(env: Env, collectionPath: string): Promise<FirestoreDoc[]> {
  const response = await googleFetch(env, `${documentsUrl(env, collectionPath)}?pageSize=300`);
  if (response.status === 404) return [];
  if (!response.ok) throw upstream("Firestore list", response.status, await safeText(response));
  const body = (await response.json()) as { documents?: FirestoreDoc[] };
  return body.documents ?? [];
}

/**
 * Sets [fields] on an existing document, only if it is still at [updateTime] (optimistic lock).
 * Returns false when someone else changed it first.
 */
export async function patchIfUnchanged(
  env: Env,
  path: string,
  fields: Record<string, FirestoreValue>,
  updateTime: string,
): Promise<boolean> {
  const params = new URLSearchParams();
  for (const name of Object.keys(fields)) params.append("updateMask.fieldPaths", name);
  params.set("currentDocument.updateTime", updateTime);
  const response = await googleFetch(env, `${documentsUrl(env, path)}?${params}`, {
    method: "PATCH",
    body: JSON.stringify({ fields }),
  });
  if (response.ok) return true;
  if (response.status === 400 || response.status === 409 || response.status === 412) {
    const text = await safeText(response);
    if (/FAILED_PRECONDITION|ABORTED/.test(text)) return false;
    throw upstream("Firestore patch", response.status, text);
  }
  throw upstream("Firestore patch", response.status, await safeText(response));
}

export async function deleteDocument(env: Env, path: string): Promise<void> {
  const response = await googleFetch(env, documentsUrl(env, path), { method: "DELETE" });
  if (!response.ok && response.status !== 404) {
    console.warn("Firestore delete failed", path, response.status, await safeText(response));
  }
}

export function stringField(doc: FirestoreDoc, name: string): string | undefined {
  const value = doc.fields?.[name];
  return value && "stringValue" in value && typeof value.stringValue === "string" ? value.stringValue : undefined;
}

export function hasField(doc: FirestoreDoc, name: string): boolean {
  const value = doc.fields?.[name];
  return value !== undefined && !(value && "nullValue" in value);
}

/** Last segment of a document name: the document id. */
export function docId(doc: FirestoreDoc): string {
  return decodeURIComponent(doc.name.slice(doc.name.lastIndexOf("/") + 1));
}

// FCM HTTP v1 -----------------------------------------------------------------------------------

export type PushResult = "sent" | "invalid-token" | "failed";

/** Sends one high-priority data message; FCM v1 has no multicast, so call once per token. */
export async function sendPush(env: Env, token: string, data: Record<string, string>): Promise<PushResult> {
  const url = `https://fcm.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/messages:send`;
  const response = await googleFetch(env, url, {
    method: "POST",
    body: JSON.stringify({ message: { token, data, android: { priority: "HIGH", ttl: "86400s" } } }),
  });
  if (response.ok) return "sent";
  const text = await safeText(response);
  if (response.status === 404 || /UNREGISTERED/.test(text)) return "invalid-token";
  if (response.status === 400 && /registration token/i.test(text)) return "invalid-token";
  console.warn("FCM send failed", response.status, text);
  return "failed";
}

function upstream(what: string, status: number, detail: string): ApiError {
  console.error(`${what} failed`, status, detail);
  return new ApiError("unavailable", "Layanan sedang bermasalah. Coba lagi sebentar lagi.");
}
