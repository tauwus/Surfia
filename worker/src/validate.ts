import { ApiError } from "./errors";
import type { ImageContext, ImageFormat } from "./config";

/** Page text sent to the LLM is cut to this many characters after collapsing whitespace. */
export const MAX_TEXT_CHARS = 12_000;
/**
 * 2 MB of base64 (about 1.5 MB of image). The app sends JPEGs of at most 1568 px, far below this;
 * a small cap keeps the free plan's per-request CPU time low.
 */
export const MAX_IMAGE_BASE64_CHARS = 2 * 1024 * 1024;
const MAX_URL_CHARS = 2_048;

const BASE64_PATTERN = /^[A-Za-z0-9+/]+={0,2}$/;
const DATA_URI_PREFIX = /^data:image\/[a-z]+;base64,/i;

export interface TextRequest {
  text: string;
  url?: string;
}

export interface DomainRequest {
  domain: string;
}

export interface ImageRequest {
  imageBase64: string;
  format: ImageFormat;
  url?: string;
  /** "page" (an image in Surfia's browser, the default) or "screen" (a screenshot of an app). */
  context: ImageContext;
}

/** Collapses every whitespace run to one space, trims, and cuts to [MAX_TEXT_CHARS]. */
export function normalizeText(text: string): string {
  let out = text.replace(/\s+/g, " ").trim();
  if (out.length > MAX_TEXT_CHARS) {
    out = out.slice(0, MAX_TEXT_CHARS);
    // Do not leave half of a surrogate pair at the end.
    const last = out.charCodeAt(out.length - 1);
    if (last >= 0xd800 && last <= 0xdbff) out = out.slice(0, -1);
    out = out.trimEnd();
  }
  return out;
}

export function parseTextRequest(data: unknown): TextRequest {
  const input = requireObject(data);
  if (typeof input.text !== "string") {
    throw new ApiError("invalid-argument", "`text` must be a string.");
  }
  const text = normalizeText(input.text);
  if (text.length === 0) {
    throw new ApiError("invalid-argument", "`text` is empty.");
  }
  return { text, url: parseUrl(input.url) };
}

const MAX_DOMAIN_CHARS = 253;
const DOMAIN_PATTERN = /^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$/;

/** A host name such as `contoh.com` (lowercased; a leading `www.` and a trailing dot dropped). */
export function parseDomainRequest(data: unknown): DomainRequest {
  const input = requireObject(data);
  if (typeof input.domain !== "string") {
    throw new ApiError("invalid-argument", "`domain` must be a string.");
  }
  const domain = input.domain.trim().toLowerCase().replace(/\.$/, "").replace(/^www\./, "");
  if (domain.length === 0 || domain.length > MAX_DOMAIN_CHARS || !DOMAIN_PATTERN.test(domain)) {
    throw new ApiError("invalid-argument", "`domain` is not a valid host name.");
  }
  return { domain };
}

export function parseImageRequest(data: unknown): ImageRequest {
  const input = requireObject(data);
  const format = parseFormat(input.format);
  if (typeof input.imageBase64 !== "string") {
    throw new ApiError("invalid-argument", "`imageBase64` must be a string.");
  }
  if (input.imageBase64.length > MAX_IMAGE_BASE64_CHARS + 64) {
    throw tooLarge();
  }
  // The image goes into a data: URL, so it must be plain base64 without a prefix or line breaks.
  const imageBase64 = input.imageBase64.replace(DATA_URI_PREFIX, "").replace(/\s+/g, "");
  if (imageBase64.length === 0) {
    throw new ApiError("invalid-argument", "`imageBase64` is empty.");
  }
  if (imageBase64.length > MAX_IMAGE_BASE64_CHARS) {
    throw tooLarge();
  }
  // Only the length and the head are checked: scanning megabytes with a regex costs CPU time the
  // free plan doesn't have. DeepSeek rejects malformed data anyway.
  if (imageBase64.length % 4 !== 0 || !BASE64_PATTERN.test(imageBase64.slice(0, 1024))) {
    throw new ApiError("invalid-argument", "`imageBase64` is not valid base64.");
  }
  if (!hasMagicBytes(imageBase64, format)) {
    throw new ApiError("invalid-argument", `Image data is not a ${format === "png" ? "PNG" : "JPEG"} file.`);
  }
  return { imageBase64, format, url: parseUrl(input.url), context: parseContext(input.context) };
}

function parseFormat(value: unknown): ImageFormat {
  if (value === "png") return "png";
  if (value === "jpeg" || value === "jpg") return "jpeg";
  throw new ApiError("invalid-argument", "`format` must be \"png\" or \"jpeg\".");
}

function parseContext(value: unknown): ImageContext {
  if (value === undefined || value === null || value === "" || value === "page") return "page";
  if (value === "screen") return "screen";
  throw new ApiError("invalid-argument", "`context` must be \"page\" or \"screen\".");
}

function parseUrl(value: unknown): string | undefined {
  if (value === undefined || value === null || value === "") return undefined;
  if (typeof value !== "string") {
    throw new ApiError("invalid-argument", "`url` must be a string.");
  }
  const url = value.trim().slice(0, MAX_URL_CHARS);
  return url.length > 0 ? url : undefined;
}

/** Checks the file signature so a wrong `format` fails here instead of at DeepSeek. */
function hasMagicBytes(base64: string, format: ImageFormat): boolean {
  let head: number[];
  try {
    head = Array.from(atob(base64.slice(0, 12)), (c) => c.charCodeAt(0));
  } catch {
    return false;
  }
  if (format === "png") {
    return head.length >= 4 && head[0] === 0x89 && head[1] === 0x50 && head[2] === 0x4e && head[3] === 0x47;
  }
  return head.length >= 3 && head[0] === 0xff && head[1] === 0xd8 && head[2] === 0xff;
}

function requireObject(data: unknown): Record<string, unknown> {
  if (typeof data !== "object" || data === null || Array.isArray(data)) {
    throw new ApiError("invalid-argument", "Request data must be an object.");
  }
  return data as Record<string, unknown>;
}

function tooLarge(): ApiError {
  return new ApiError("invalid-argument", "Image is too large (max 2 MB of base64).");
}
