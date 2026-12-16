/** Whether the sky has just turned wet: it was not raining on the last look and is now. The very first look never counts. */
export function rainStarted(before: boolean | null, now: boolean): boolean {
  return before === false && now;
}
