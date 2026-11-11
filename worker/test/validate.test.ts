import { describe, expect, it } from "vitest";
import { normalizeText, parseImageRequest } from "../src/validate";
import { parseClassification } from "../src/jev";

describe("validation and Jev parsing", () => {
  it("collapses whitespace and cuts long text", () => {
    expect(normalizeText("  a \n\t b  ")).toBe("a b");
    expect(normalizeText("x".repeat(20_000))).toHaveLength(12_000);
  });

  it("checks image magic bytes without decoding everything", () => {
    const jpeg = btoa(String.fromCharCode(0xff, 0xd8, 0xff, 0xe0, 0, 0)) + "A".repeat(8);
    expect(parseImageRequest({ imageBase64: jpeg, format: "jpeg" }).format).toBe("jpg");
    expect(() => parseImageRequest({ imageBase64: jpeg, format: "png" })).toThrow();
  });

  it("fills missing probabilities and picks the argmax", () => {
    const result = parseClassification({ answers: { kategori: { probabilities: { judi: 0.9, aman: 0.1 } } } });
    expect(result.category).toBe("judi");
    expect(result.probabilities.kekerasan).toBe(0);
  });
});
