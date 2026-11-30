/**
 * Fixed-window call counter per key (uid).
 *
 * Best-effort only: the map lives in one function instance's memory, so the real limit grows with
 * the number of running instances and resets on cold start. It stops a single runaway client from
 * burning the DeepSeek balance; `maxInstances` caps the total. Use App Check / a Firestore counter if a
 * hard limit is ever needed.
 */
export class RateLimiter {
  private readonly windows = new Map<string, { start: number; count: number }>();

  constructor(
    private readonly limit: number,
    private readonly windowMs: number,
    private readonly now: () => number = Date.now,
  ) {}

  /** Records one call for [key]; returns false when the key is over the limit in this window. */
  tryAcquire(key: string): boolean {
    const now = this.now();
    if (this.windows.size > 10_000) this.prune(now);
    const window = this.windows.get(key);
    if (!window || now - window.start >= this.windowMs) {
      this.windows.set(key, { start: now, count: 1 });
      return true;
    }
    if (window.count >= this.limit) return false;
    window.count++;
    return true;
  }

  private prune(now: number): void {
    for (const [key, window] of this.windows) {
      if (now - window.start >= this.windowMs) this.windows.delete(key);
    }
  }
}
