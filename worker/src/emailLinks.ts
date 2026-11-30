import type { Env } from "./env";

/*
 * Links in Surfia's emails (verification, password reset) point to https://<EMAIL_LINK_HOST>/auth/action.
 *
 * On an Android phone with Surfia installed, Android App Links open the app (verified through
 * /.well-known/assetlinks.json below), and the app decides whether this phone is the one in the
 * process; if not, it opens the same link on /auth/web in the browser. Elsewhere the browser shows
 * Surfia's own page (actionPage.ts). Only other modes (email change, recovery) are forwarded to
 * Firebase's action page. The code is never used on GET: mail scanners open links before the user does.
 */

export const ACTION_PATH = "/auth/action";
export const ASSET_LINKS_PATH = "/.well-known/assetlinks.json";

/** Query parameters Firebase puts in the link that its action page needs. Nothing else is forwarded. */
const FORWARDED_PARAMS = ["mode", "oobCode", "apiKey", "lang"] as const;

/** 302 to `https://<project>.firebaseapp.com/__/auth/action` with the same mode and code. */
export function forwardEmailAction(url: URL, env: Env): Response {
  const target = new URL(`https://${env.FIREBASE_PROJECT_ID}.firebaseapp.com/__/auth/action`);
  for (const name of FORWARDED_PARAMS) {
    const value = url.searchParams.get(name);
    if (value) target.searchParams.set(name, value);
  }
  if (!target.searchParams.has("mode") || !target.searchParams.has("oobCode")) {
    return htmlPage(400, "Link tidak lengkap", "Link ini tidak lengkap. Buka lagi link dari email Surfia, atau kirim ulang dari aplikasi.");
  }
  return new Response(null, { status: 302, headers: { Location: target.toString(), "Cache-Control": "no-store" } });
}

/**
 * Digital Asset Links: lets Android open https://<this host>/auth/action in Surfia without asking.
 * ANDROID_CERT_SHA256 lists the signing certificates (comma-separated SHA-256 fingerprints).
 */
export function assetLinks(env: Env): Response {
  const fingerprints = (env.ANDROID_CERT_SHA256 ?? "")
    .split(",")
    .map((value) => value.trim().toUpperCase())
    .filter((value) => /^([0-9A-F]{2}:){31}[0-9A-F]{2}$/.test(value));
  const statements = fingerprints.length === 0 ? [] : [
    {
      relation: ["delegate_permission/common.handle_all_urls"],
      target: {
        namespace: "android_app",
        package_name: env.ANDROID_PACKAGE_NAME,
        sha256_cert_fingerprints: fingerprints,
      },
    },
  ];
  return new Response(JSON.stringify(statements), {
    status: 200,
    headers: { "Content-Type": "application/json", "Cache-Control": "public, max-age=300" },
  });
}

function htmlPage(status: number, title: string, message: string): Response {
  const body = `<!doctype html><html lang="id"><head><meta charset="utf-8">` +
    `<meta name="viewport" content="width=device-width,initial-scale=1"><title>${title}</title></head>` +
    `<body style="font-family:sans-serif;max-width:32rem;margin:3rem auto;padding:0 1rem">` +
    `<h1 style="font-size:1.4rem">${title}</h1><p>${message}</p></body></html>`;
  return new Response(body, { status, headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
}
