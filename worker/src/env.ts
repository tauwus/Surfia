/** Bindings, vars and secrets of the Worker (see wrangler.toml). */
export interface Env {
  FIREBASE_PROJECT_ID: string;
  /** Android app for App Links (/.well-known/assetlinks.json). */
  ANDROID_PACKAGE_NAME: string;
  /** Comma-separated SHA-256 fingerprints of the certificates that sign the app (not secret). */
  ANDROID_CERT_SHA256?: string;
  /** Host of the links in Surfia's own emails, e.g. api.surfia.my.id (must route to this Worker). */
  EMAIL_LINK_HOST: string;
  /** Sender of Surfia's own emails, e.g. `Surfia <noreply@surfia.my.id>` (domain verified in Resend). */
  EMAIL_FROM: string;
  /** Optional: Resend API key. Without it the app sends Firebase's own verification email. */
  RESEND_API_KEY?: string;
  /** JSON of a Firebase service-account key. */
  GOOGLE_SERVICE_ACCOUNT?: string;
  /**
   * Optional: DeepSeek API key (platform.deepseek.com). Without it /v1/classify/* answers 503 and
   * the app falls back to keywords.
   */
  DEEPSEEK_API_KEY?: string;
  /** Optional: DeepSeek model id (wrangler.toml var); deepseek.ts has the default. */
  DEEPSEEK_MODEL?: string;
}
