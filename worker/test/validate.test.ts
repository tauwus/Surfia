import { describe, expect, it } from "vitest";
import { normalizeText, parseDomainRequest, parseImageRequest } from "../src/validate";

describe("validation", () => {
  it("collapses whitespace and cuts long text", () => {
    expect(normalizeText("  a \n\t b  ")).toBe("a b");
    expect(normalizeText("x".repeat(20_000))).toHaveLength(12_000);
  });

  it("checks image magic bytes without decoding everything", () => {
    const jpeg = btoa(String.fromCharCode(0xff, 0xd8, 0xff, 0xe0, 0, 0)) + "A".repeat(8);
    expect(parseImageRequest({ imageBase64: jpeg, format: "jpeg" }).format).toBe("jpeg");
    expect(parseImageRequest({ imageBase64: jpeg, format: "jpg" }).format).toBe("jpeg");
    expect(() => parseImageRequest({ imageBase64: jpeg, format: "png" })).toThrow();
    expect(parseImageRequest({ imageBase64: jpeg, format: "jpeg" }).context).toBe("page");
    expect(parseImageRequest({ imageBase64: jpeg, format: "jpeg", context: "screen" }).context).toBe("screen");
    expect(() => parseImageRequest({ imageBase64: jpeg, format: "jpeg", context: "app" })).toThrow();
  });

  it("accepts a host name and normalizes it", () => {
    expect(parseDomainRequest({ domain: " WWW.Contoh-Situs.co.id. " })).toEqual({ domain: "contoh-situs.co.id" });
    expect(parseDomainRequest({ domain: "slot88.xyz" })).toEqual({ domain: "slot88.xyz" });
  });

  it("rejects anything that is not a host name", () => {
    for (const domain of ["", "localhost", "https://a.com", "a.com/x", "a b.com", "-a.com", "a..com", 42]) {
      expect(() => parseDomainRequest({ domain })).toThrow();
    }
    expect(() => parseDomainRequest({ domain: "a".repeat(250) + ".com" })).toThrow();
  });
});
