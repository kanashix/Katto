type Window = { count: number; until: number };

/** Per-process protection; a multi-instance deployment needs a shared limiter. */
export function createTokenLimiter(
  maximum = 10,
  windowMs = 60_000,
  now: () => number = Date.now,
): (userId: string) => number {
  const windows = new Map<string, Window>();
  return (userId) => {
    const time = now();
    for (const [id, window] of windows) {
      if (window.until <= time) windows.delete(id);
    }
    const window = windows.get(userId);
    if (window && window.count >= maximum) {
      return Math.max(1, Math.ceil((window.until - time) / 1000));
    }
    if (window) window.count += 1;
    else if (windows.size < 10_000) windows.set(userId, { count: 1, until: time + windowMs });
    else return Math.ceil(windowMs / 1000);
    return 0;
  };
}
