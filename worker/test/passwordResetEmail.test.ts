import { afterEach, describe, expect, it, vi } from "vitest";
import type { Env } from "../src/env";
import { ApiError } from "../src/errors";

vi.mock("../src/google", () => ({
  googleFetch: vi.fn(),
  safeText: async (response: Response) => response.text(),
}));

const { googleFetch } = await import("../src/google");
const { parsePasswordResetRequest, passwordResetHtml, sendPasswordResetEmail } = await import("../src/passwordResetEmail");

const env: Env = {
  FIREBASE_PROJECT_ID: "surfia-app",
  ANDROID_PACKAGE_NAME: "com.ayomancing.surfia",
  EMAIL_LINK_HOST: "surfia.my.id",
  EMAIL_FROM: "Surfia <noreply@surfia.my.id>",
  RESEND_API_KEY: "re_x",
};

const firebaseLink = "https://surfia-app.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=R3SET&apiKey=KEY&lang=en";

afterEach(() => {
  vi.restoreAllMocks();
  vi.mocked(googleFetch).mockReset();
});

describe("password reset email", () => {
  it("cleans the address and rejects a bad one", () => {
    expect(parsePasswordResetRequest({ email: "  Ayah@Contoh.COM " })).toBe("ayah@contoh.com");
    expect(() => parsePasswordResetRequest({ email: "bukan-email" })).toThrow(ApiError);
    expect(() => parsePasswordResetRequest({})).toThrow(ApiError);
  });

  it("sends Firebase's reset code on Surfia's own link through Resend", async () => {
    vi.mocked(googleFetch).mockResolvedValue(Response.json({ oobLink: firebaseLink }));
    const resend = vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ id: "m1" }));

    expect(await sendPasswordResetEmail(env, "a1@contoh.com", "1.1.1.1")).toEqual({ sent: true });

    const request = JSON.parse(String(vi.mocked(googleFetch).mock.calls[0]![2]!.body));
    expect(request).toEqual({ requestType: "PASSWORD_RESET", email: "a1@contoh.com", returnOobLink: true });
    const mail = JSON.parse(String(resend.mock.calls[0]![1]!.body));
    expect(mail.to).toEqual(["a1@contoh.com"]);
    expect(mail.text).toContain("https://surfia.my.id/auth/action?mode=resetPassword&oobCode=R3SET&apiKey=KEY&lang=id");
  });

  it("answers the same for an unknown address and sends nothing", async () => {
    vi.mocked(googleFetch).mockResolvedValue(new Response('{"error":{"message":"EMAIL_NOT_FOUND"}}', { status: 400 }));
    const resend = vi.spyOn(globalThis, "fetch");

    expect(await sendPasswordResetEmail(env, "a2@contoh.com", "2.2.2.2")).toEqual({ sent: true });
    expect(resend).not.toHaveBeenCalled();
  });

  it("treats a 200 without a link (enumeration protection) as an unknown address", async () => {
    vi.mocked(googleFetch).mockResolvedValue(Response.json({ email: "a5@contoh.com" }));
    const resend = vi.spyOn(globalThis, "fetch");

    expect(await sendPasswordResetEmail(env, "a5@contoh.com", "5.5.5.5")).toEqual({ sent: true });
    expect(resend).not.toHaveBeenCalled();
  });

  it("limits one email a minute per address", async () => {
    vi.mocked(googleFetch).mockResolvedValue(Response.json({ oobLink: firebaseLink }));
    vi.spyOn(globalThis, "fetch").mockResolvedValue(Response.json({ id: "m1" }));

    await sendPasswordResetEmail(env, "a3@contoh.com", "3.3.3.3");
    const error = await sendPasswordResetEmail(env, "a3@contoh.com", "3.3.3.4").catch((e) => e);
    expect(error.code).toBe("resource-exhausted");
  });

  it("asks the app to fall back to Firebase's email without a Resend key", async () => {
    const error = await sendPasswordResetEmail({ ...env, RESEND_API_KEY: undefined }, "a4@contoh.com", null).catch((e) => e);
    expect(error.code).toBe("unavailable");
    expect(error.details).toEqual({ fallback: true });
  });

  it("escapes the link in the HTML", () => {
    expect(passwordResetHtml("https://surfia.my.id/auth/action?a=1&b=2")).toContain('href="https://surfia.my.id/auth/action?a=1&amp;b=2"');
  });
});
