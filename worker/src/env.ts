/** Bindings, vars and secrets of the Worker (see wrangler.toml). */
export interface Env {
  FIREBASE_PROJECT_ID: string;
  /** JSON of a Firebase service-account key. */
  GOOGLE_SERVICE_ACCOUNT?: string;
  /** Optional: without it /v1/classify/* answers 503 and the app falls back to keywords. */
  TYPESAFE_API_KEY?: string;
}
