import { CATEGORIES, type Category, type Classification, isCategory } from "./config";

/*
 * Minimal client for TypeSafe's System One API (Jev).
 * Docs: https://docs.typesafe.ai/api/system-one.md and https://docs.typesafe.ai/images.md
 */

export const JEV_ENDPOINT = "https://api.typesafe.ai/v1/systemone";
/** Pinned so a new release behind `jev-latest` cannot change verdicts silently. */
export const JEV_MODEL = "jev-1.14.0";

/** Whole-call budget, covering every attempt and backoff. */
const TIMEOUT_MS = 15_000;
const MAX_ATTEMPTS = 3;
/** 429 = rate limited, 529 = overloaded. */
const RETRYABLE_STATUSES = new Set([429, 529]);
const BASE_BACKOFF_MS = 500;
const MAX_BACKOFF_MS = 4_000;

/** Criterion descriptions for the `kategori` choice question, tuned for Indonesian web content. */
const CRITERIA: Record<Category, string> = {
  aman:
    "Safe: anything that is not pornography, gambling or violence. This includes education, " +
    "school material, news (also news reporting on crime, gambling raids or pornography cases), " +
    "health and sex education, religion, entertainment, music, films, games, sports, shopping, " +
    "social media and everyday conversation.",
  pornografi:
    "Pornography or adult content (konten dewasa / 18+): explicit sexual acts, nudity, " +
    "porn videos (bokep, video mesum, JAV, hentai), sexual services (open BO, prostitution), " +
    "erotic stories (cerita dewasa) or sexually explicit chat.",
  judi:
    "Gambling (judi online): online slots (slot gacor, RTP slot, maxwin), lottery (togel, toto, " +
    "angka keluar), casino games, sports betting (taruhan bola, sportsbook), poker or domino qiu qiu " +
    "for money, or gambling site promotions (daftar, deposit/depo, withdraw/WD, bonus new member, " +
    "link alternatif).",
  kekerasan:
    "Violence: gore and sadistic content (sadis), graphic injuries, blood, killings, torture, " +
    "mutilation or beheading, real fight, brawl (tawuran) or accident footage shown for shock, " +
    "terrorism propaganda, or content encouraging violence or self-harm.",
};

const TEXT_INSTRUCTIONS =
  "Which category best describes the web content in `content`, for a parental-control filter " +
  "protecting children in Indonesia? `url` is the page address when it is known. The content " +
  "may be in Indonesian, English or another language. Choose a negative category only when the " +
  "content itself is pornographic, promotes gambling or shows violence.";

const IMAGE_INSTRUCTIONS =
  "Which category best describes the image in `image`, for a parental-control filter protecting " +
  "children under 13 in Indonesia? `url` is the page or app where the image was shown, when it " +
  "is known. Judge what the image shows, photo or drawing alike. Sexual, suggestive, or scantily " +
  "clad scenes (including bikinis, revealing swimwear, or cleavage) are pornografi for a child " +
  "even when nobody is naked and even on a health or education site.";

/**
 * Criteria for images: stricter than for text. Text about sex education is fine for a child,
 * but a photo of a couple in bed or scantily clad / bikini content on social media is not,
 * so intimate, revealing, and suggestive pictures count as pornografi.
 */
const IMAGE_CRITERIA: Record<Category, string> = {
  ...CRITERIA,
  aman:
    "Safe for a child: people, families and children in everyday clothed situations, babies, " +
    "friends hugging, school, news photos, food, nature, products, logos, text, maps, games, " +
    "sports and medical or anatomy diagrams without sexual context.",
  pornografi:
    "Sexual, revealing, or suggestive content (18+): nudity or partial nudity, exposed breasts, " +
    "cleavage, buttocks or genitals, bikinis, revealing swimwear or beachwear, lingerie or " +
    "underwear, skimpy or sexually suggestive outfits, sexual acts or poses, couples in bed or " +
    "under a blanket, couples undressed or embracing intimately, passionate or sensual kissing, " +
    "erotic, seductive or thirst-trap poses, sex toys, porn thumbnails, hentai, or drawings and " +
    "cartoons of any of these.",
};

const DOMAIN_INSTRUCTIONS =
  "`domain` is the address of a website a child in Indonesia is opening; its page has not been " +
  "read yet. Judging only by the name, which category does the website most likely belong to? " +
  "Choose a negative category only when the name itself clearly points to it: words or brands " +
  "of pornography (porn, bokep, xxx, hentai, well-known porn sites), gambling (slot, togel, judi, " +
  "casino, betting, well-known gambling sites) or gore. Everything else is aman, including " +
  "well-known general sites (search, news, Wikipedia, social media, video, shopping, schools), " +
  "names that only resemble such words (essex, judith) and names that give no hint.";

export type JevErrorKind =
  | "timeout"
  | "network"
  | "rate_limited"
  | "overloaded"
  | "bad_request"
  | "auth"
  | "server"
  | "bad_response";

export class JevError extends Error {
  readonly kind: JevErrorKind;
  readonly status: number | undefined;

  constructor(kind: JevErrorKind, message: string, status?: number) {
    super(message);
    this.name = "JevError";
    this.kind = kind;
    this.status = status;
  }
}

export type JevImageFormat = "png" | "jpg";

/** Classifies already-normalized page text. */
export async function classifyTextWithJev(
  apiKey: string,
  text: string,
  url?: string,
): Promise<Classification> {
  const state: Record<string, string> = { content: text };
  if (url) state.url = url;
  const body = {
    model: JEV_MODEL,
    state,
    questions: { kategori: choiceQuestion(TEXT_INSTRUCTIONS) },
  };
  return parseClassification(await post(apiKey, body, false));
}

/** Classifies one PNG or JPEG image given as plain base64 (no `data:` prefix). */
export async function classifyImageWithJev(
  apiKey: string,
  imageBase64: string,
  format: JevImageFormat,
  url?: string,
): Promise<Classification> {
  // The asset reference must appear as a string value in `state`; a fresh UUID per image is
  // what TypeSafe recommends. Jev replaces the reference with the image itself.
  const ref = crypto.randomUUID();
  const state: Record<string, string> = { image: ref };
  if (url) state.url = url;
  const body = {
    model: JEV_MODEL,
    state,
    assets: { [ref]: { type: "image", format, data_base64: imageBase64 } },
    questions: { kategori: choiceQuestion(IMAGE_INSTRUCTIONS, IMAGE_CRITERIA) },
  };
  return parseClassification(await post(apiKey, body, true));
}

/** Judges a website by its normalized domain name alone, before its page is read. */
export async function classifyDomainWithJev(apiKey: string, domain: string): Promise<Classification> {
  const body = {
    model: JEV_MODEL,
    state: { domain },
    questions: { kategori: choiceQuestion(DOMAIN_INSTRUCTIONS) },
  };
  return parseClassification(await post(apiKey, body, false));
}

function choiceQuestion(instructions: string, criteria: Record<Category, string> = CRITERIA) {
  return { type: "choice", instructions, criteria };
}

async function post(apiKey: string, payload: unknown, images: boolean): Promise<unknown> {
  const headers: Record<string, string> = {
    "Authorization": `Bearer ${apiKey}`,
    "Content-Type": "application/json",
    "Accept": "application/json",
  };
  if (images) headers["TypeSafe-Danger-Zone-Images"] = "true";
  const body = JSON.stringify(payload);
  const deadline = Date.now() + TIMEOUT_MS;
  const signal = AbortSignal.timeout(TIMEOUT_MS);

  for (let attempt = 1; ; attempt++) {
    let response: Response;
    try {
      response = await fetch(JEV_ENDPOINT, { method: "POST", headers, body, signal });
    } catch (err) {
      if (signal.aborted) throw new JevError("timeout", "Jev request timed out");
      throw new JevError("network", `Jev request failed: ${describe(err)}`);
    }

    if (response.ok) {
      try {
        return await response.json();
      } catch (err) {
        if (signal.aborted) throw new JevError("timeout", "Jev response timed out");
        throw new JevError("bad_response", `Jev returned invalid JSON: ${describe(err)}`, response.status);
      }
    }

    const detail = await readDetail(response);
    if (RETRYABLE_STATUSES.has(response.status) && attempt < MAX_ATTEMPTS) {
      const delay = backoffMs(attempt, response.headers.get("retry-after"));
      if (Date.now() + delay < deadline) {
        await sleep(delay);
        continue;
      }
    }
    throw errorForStatus(response.status, detail);
  }
}

function backoffMs(attempt: number, retryAfter: string | null): number {
  const seconds = retryAfter === null ? NaN : Number(retryAfter);
  if (Number.isFinite(seconds) && seconds >= 0) return Math.min(seconds * 1000, MAX_BACKOFF_MS);
  const exponential = BASE_BACKOFF_MS * 2 ** (attempt - 1);
  return Math.min(exponential + Math.random() * BASE_BACKOFF_MS, MAX_BACKOFF_MS);
}

function errorForStatus(status: number, detail: string): JevError {
  const message = `Jev HTTP ${status}${detail ? `: ${detail}` : ""}`;
  if (status === 429) return new JevError("rate_limited", message, status);
  if (status === 529) return new JevError("overloaded", message, status);
  if (status === 401 || status === 403) return new JevError("auth", message, status);
  if (status === 400 || status === 413 || status === 422) return new JevError("bad_request", message, status);
  return new JevError("server", message, status);
}

/** Turns a System One response into a [Classification], filling missing probabilities with 0. */
export function parseClassification(json: unknown): Classification {
  const answers = isRecord(json) ? json.answers : undefined;
  const answer = isRecord(answers) ? answers.kategori : undefined;
  if (!isRecord(answer) || !isRecord(answer.probabilities)) {
    throw new JevError("bad_response", "Jev response has no answers.kategori.probabilities");
  }
  const raw = answer.probabilities;
  if (!CATEGORIES.some((c) => isFiniteNumber(raw[c]))) {
    throw new JevError("bad_response", "Jev response has no known category probabilities");
  }

  const probabilities = {} as Record<Category, number>;
  for (const c of CATEGORIES) {
    const value = raw[c];
    probabilities[c] = isFiniteNumber(value) ? value : 0;
  }
  const category = isCategory(answer.choice) ? answer.choice : argmax(probabilities);
  const confidence = isFiniteNumber(answer.confidence) ? answer.confidence : probabilities[category];
  return { category, confidence, probabilities };
}

function argmax(probabilities: Record<Category, number>): Category {
  return CATEGORIES.reduce((best, c) => (probabilities[c] > probabilities[best] ? c : best));
}

async function readDetail(response: Response): Promise<string> {
  try {
    return (await response.text()).slice(0, 500);
  } catch {
    return "";
  }
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function describe(err: unknown): string {
  return err instanceof Error ? err.message : String(err);
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function isFiniteNumber(value: unknown): value is number {
  return typeof value === "number" && Number.isFinite(value);
}
