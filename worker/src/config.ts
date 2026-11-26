/** Category ids, the same strings as `ContentCategory.id` in the app and the keys of the LLM answer. */
export const CATEGORIES = ["aman", "pornografi", "judi", "kekerasan"] as const;
export type Category = (typeof CATEGORIES)[number];

export function isCategory(value: unknown): value is Category {
  return typeof value === "string" && (CATEGORIES as readonly string[]).includes(value);
}

/** Image formats the classify endpoint accepts. */
export type ImageFormat = "png" | "jpeg";

/** Where an image to classify was seen: on a page in Surfia's browser, or a screenshot of an app. */
export type ImageContext = "page" | "screen";

/**
 * What the app does with the content: show it, cover only that image (browser images), or block
 * the whole page or screen.
 */
export type Action = "allow" | "censor" | "block";

/**
 * What the classify endpoints return. The LLM picks a category and an action instead of scoring,
 * so `confidence` is 1 and `probabilities` is 1 for `category`, 0 for the others (kept, with all
 * four keys, for app builds that still apply a threshold to them).
 */
export interface Classification {
  category: Category;
  confidence: number;
  probabilities: Record<Category, number>;
  action: Action;
  /** Whether the parent should be told (an incident and a push). */
  notifyParent: boolean;
}
