import { afterEach, describe, expect, it, vi } from "vitest";
import { actionPage } from "../src/actionPage";
import { errorFrom, parseActionRequest, runEmailAction } from "../src/emailActions";
import type { Env } from "../src/env";
import { ApiError } from "../src/errors";

const env: Env = {
  FIREBASE_PROJECT_ID: "surfia-app",
  ANDROID_PACKAGE_NAME: "com.ayomancing.surfia",
  EMAIL_LINK_HOST: "surfia.my.id",
  EMAIL_FROM: "Surfia <noreply@surfia.my.id>",
};
const KEY = "AIzaSyTESTKEY_0123456789abcdef";

afterEach(() => vi.restoreAllMocks());

describe("email action API", () => {
  it("needs a code and a key, and a long enough new password", () => {
    expect(parseActionRequest({ action: "check", oobCode: "c", apiKey: KEY })).toEqual({ action: "check", oobCode: "c", apiKey: KEY });
    expect(() => parseActionRequest({ action: "check", apiKey: KEY })).toThrow(ApiError);
    expect(() => parseActionRequest({ action: "check", oobCode: "c", apiKey: "bad key" })).toThrow(ApiError);
    const weak = (() => { try { parseActionRequest({ action: "resetPassword", oobCode: "c", apiKey: KEY, newPassword: "12345" }); } catch (e) { return e as ApiError; } })();
    expect(weak?.details).toEqual({ reason: "weak-password" });
    expect(() => parseActionRequest({ action: "deleteAccount", oobCode: "c", apiKey: KEY })).toThrow(ApiError);
  });

  it("checks a code without using it, and reports its mode and email", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ email: "a@b.co", requestType: "PASSWORD_RESET" }));

    expect(await runEmailAction({ action: "check", oobCode: "C0DE", apiKey: KEY }, "1.1.1.1")).toEqual({ mode: "resetPassword", email: "a@b.co" });
    const [url, init] = fetchSpy.mock.calls[0]!;
    expect(String(url)).toBe(`https://identitytoolkit.googleapis.com/v1/accounts:resetPassword?key=${KEY}`);
    expect(JSON.parse(String(init!.body))).toEqual({ oobCode: "C0DE" });
  });

  it("verifies through accounts:update and resets through accounts:resetPassword", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch").mockImplementation(async () => Response.json({ email: "a@b.co" }));

    await runEmailAction({ action: "verifyEmail", oobCode: "V", apiKey: KEY }, "2.2.2.2");
    await runEmailAction({ action: "resetPassword", oobCode: "R", apiKey: KEY, newPassword: "rahasia1" }, "2.2.2.2");

    expect(String(fetchSpy.mock.calls[0]![0])).toContain("/accounts:update?");
    expect(JSON.parse(String(fetchSpy.mock.calls[1]![1]!.body))).toEqual({ oobCode: "R", newPassword: "rahasia1" });
  });

  it("maps Firebase's errors to what the page shows", () => {
    expect(errorFrom({ error: { message: "EXPIRED_OOB_CODE" } }).details).toEqual({ reason: "invalid-link" });
    expect(errorFrom({ error: { message: "INVALID_OOB_CODE" } }).code).toBe("failed-precondition");
    expect(errorFrom({ error: { message: "WEAK_PASSWORD : Password should be at least 6 characters" } }).details).toEqual({ reason: "weak-password" });
    expect(errorFrom({ error: { message: "API key not valid. Please pass a valid API key." } }).code).toBe("unavailable");
  });
});

describe("action page", () => {
  it("serves Surfia's page for verify and reset links, locked down and never cached", async () => {
    for (const mode of ["verifyEmail", "resetPassword"]) {
      const response = actionPage(new URL(`https://surfia.my.id/auth/action?mode=${mode}&oobCode=c&apiKey=${KEY}`), env);
      expect(response.status).toBe(200);
      expect(response.headers.get("Cache-Control")).toBe("no-store");
      expect(response.headers.get("Referrer-Policy")).toBe("no-referrer");
      const csp = response.headers.get("Content-Security-Policy")!;
      expect(csp).toContain("default-src 'none'");
      expect(csp).toContain("frame-ancestors 'none'");
      const html = await response.text();
      const nonce = /script-src 'nonce-([0-9a-f]+)'/.exec(csp)![1];
      expect(html).toContain(`<script nonce="${nonce}">`);
      // The code is read in the page, never written into it.
      expect(html).not.toContain("oobCode=c");
      expect(html).not.toContain("firebaseapp.com");
    }
  });

  it("still forwards other modes to Firebase", () => {
    const response = actionPage(new URL("https://surfia.my.id/auth/action?mode=recoverEmail&oobCode=c"), env);
    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toContain("surfia-app.firebaseapp.com/__/auth/action");
  });
});
