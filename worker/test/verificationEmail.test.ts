import { afterEach, describe, expect, it, vi } from "vitest";
import type { Env } from "../src/env";
import { ApiError } from "../src/errors";
import { sendVerificationEmail, verificationHtml, verificationLink } from "../src/verificationEmail";

const env: Env = {
  FIREBASE_PROJECT_ID: "surfia-app",
  ANDROID_PACKAGE_NAME: "com.ayomancing.surfia",
  EMAIL_LINK_HOST: "api.surfia.my.id",
  EMAIL_FROM: "Surfia <noreply@surfia.my.id>",
};

afterEach(() => vi.restoreAllMocks());

describe("verification email", () => {
  it("moves Firebase's code onto Surfia's own link", () => {
    const link = new URL(verificationLink(env, "https://surfia-app.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=C0DE&apiKey=KEY&lang=en"));
    expect(link.origin + link.pathname).toBe("https://api.surfia.my.id/auth/action");
    expect(Object.fromEntries(link.searchParams)).toEqual({ mode: "verifyEmail", oobCode: "C0DE", apiKey: "KEY", lang: "id" });
  });

  it("escapes the name and link in the HTML", () => {
    const html = verificationHtml("https://api.surfia.my.id/auth/action?a=1&b=2", "<b>Budi</b>");
    expect(html).toContain("Halo &lt;b&gt;Budi&lt;/b&gt;,");
    expect(html).toContain('href="https://api.surfia.my.id/auth/action?a=1&amp;b=2"');
  });

  it("asks the app to fall back to Firebase's email without a Resend key", async () => {
    const error = await sendVerificationEmail(env, { uid: "u1", email: "a@b.c", emailVerified: false }).catch((e) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect(error.code).toBe("unavailable");
    expect(error.details).toEqual({ fallback: true });
  });

  it("does nothing for an address that is already verified", async () => {
    const fetchSpy = vi.spyOn(globalThis, "fetch");
    const result = await sendVerificationEmail({ ...env, RESEND_API_KEY: "re_x" }, { uid: "u2", email: "a@b.c", emailVerified: true });
    expect(result).toEqual({ sent: false, alreadyVerified: true, email: "a@b.c" });
    expect(fetchSpy).not.toHaveBeenCalled();
  });
});
