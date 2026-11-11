/** Category ids, the same strings as `ContentCategory.id` in the app and the Jev criteria names. */
export const CATEGORIES = ["aman", "pornografi", "judi", "kekerasan"] as const;
export type Category = (typeof CATEGORIES)[number];

export function isCategory(value: unknown): value is Category {
  return typeof value === "string" && (CATEGORIES as readonly string[]).includes(value);
}

/** What both classify endpoints return. `probabilities` always has all four keys. */
export interface Classification {
  category: Category;
  confidence: number;
  probabilities: Record<Category, number>;
}
