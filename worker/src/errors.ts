/**
 * Error codes the app understands. They keep the names of the Firebase callable codes the
 * previous backend used, so the Android side maps them the same way.
 */
export type ErrorCode =
  | "invalid-argument"
  | "unauthenticated"
  | "permission-denied"
  | "not-found"
  | "failed-precondition"
  | "resource-exhausted"
  | "deadline-exceeded"
  | "unavailable"
  | "internal";

const STATUS: Record<ErrorCode, number> = {
  "invalid-argument": 400,
  "unauthenticated": 401,
  "permission-denied": 403,
  "not-found": 404,
  "failed-precondition": 412,
  "resource-exhausted": 429,
  "deadline-exceeded": 504,
  "unavailable": 503,
  "internal": 500,
};

/** Thrown by handlers; becomes `{ error: { code, message, details } }` with the matching status. */
export class ApiError extends Error {
  readonly code: ErrorCode;
  readonly details: Record<string, unknown> | undefined;

  constructor(code: ErrorCode, message: string, details?: Record<string, unknown>) {
    super(message);
    this.name = "ApiError";
    this.code = code;
    this.details = details;
  }

  get status(): number {
    return STATUS[this.code];
  }
}

export function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...headers },
  });
}

export function errorResponse(err: ApiError): Response {
  const headers: Record<string, string> = {};
  const retry = err.details?.retryAfterSeconds;
  if (typeof retry === "number") headers["Retry-After"] = String(retry);
  return json({ error: { code: err.code, message: err.message, details: err.details ?? {} } }, err.status, headers);
}
