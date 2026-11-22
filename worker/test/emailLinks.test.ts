import { describe, expect, it } from "vitest";
import { assetLinks, forwardEmailAction } from "../src/emailLinks";
import type { Env } from "../src/env";

const env: Env = {
  FIREBASE_PROJECT_ID: "surfia-app",
  ANDROID_PACKAGE_NAME: "com.ayomancing.surfia",
  EMAIL_LINK_HOST: "api.surfia.my.id",
  EMAIL_FROM: "Surfia <noreply@surfia.my.id>",
  ANDROID_CERT_SHA256: "0c:c0:4a:62:db:15:42:2e:68:c1:97:b6:82:60:5d:75:74:b8:55:b7:cc:d4:72:65:e7:54:b4:c4:56:9c:d0:4b, bad",
};

describe("email action links", () => {
  it("forwards only Firebase's own parameters to its action page", () => {
    const url = new URL("https://api.surfia.my.id/auth/action?mode=verifyEmail&oobCode=abc&apiKey=k&lang=id&continueUrl=https://evil.example");
    const response = forwardEmailAction(url, env);
    expect(response.status).toBe(302);
    const location = new URL(response.headers.get("Location")!);
    expect(location.origin).toBe("https://surfia-app.firebaseapp.com");
    expect(location.pathname).toBe("/__/auth/action");
    expect(Object.fromEntries(location.searchParams)).toEqual({ mode: "verifyEmail", oobCode: "abc", apiKey: "k", lang: "id" });
  });

  it("answers 400 when the code is missing", () => {
    const response = forwardEmailAction(new URL("https://api.surfia.my.id/auth/action?mode=verifyEmail"), env);
    expect(response.status).toBe(400);
  });

  it("publishes valid fingerprints for App Links", async () => {
    const response = assetLinks(env);
    expect(response.headers.get("Content-Type")).toBe("application/json");
    const [statement] = (await response.json()) as Array<{ target: { package_name: string; sha256_cert_fingerprints: string[] } }>;
    expect(statement!.target.package_name).toBe("com.ayomancing.surfia");
    expect(statement!.target.sha256_cert_fingerprints).toEqual([
      "0C:C0:4A:62:DB:15:42:2E:68:C1:97:B6:82:60:5D:75:74:B8:55:B7:CC:D4:72:65:E7:54:B4:C4:56:9C:D0:4B",
    ]);
  });
});
