import { describe, expect, test } from "bun:test";
import { ago, assess, needsAutostart, overall, type HealthFacts } from "./widget-health";

const NOW = 1_800_000_000_000;
const MIN = 60_000;
const H = 60 * MIN;
const good: HealthFacts = {
  count: 2,
  lastUpdateAt: NOW - 10 * MIN,
  notificationsGranted: true,
  batteryUnrestricted: true,
  manufacturer: "google",
  pausedWhenUnused: false,
};
const by = (f: HealthFacts) => Object.fromEntries(assess(f, NOW).map((x) => [x.check, x.status]));

describe("assess", () => {
  test("a fresh widget on a well-set phone is all fine", () => {
    expect(overall(assess(good, NOW))).toBe("ok");
    expect(assess(good, NOW).find((x) => x.check === "fresh")?.value).toBe("10 min");
  });

  test("freshness goes ok, warn, bad with age", () => {
    expect(by({ ...good, lastUpdateAt: NOW - 2 * H }).fresh).toBe("ok");
    expect(by({ ...good, lastUpdateAt: NOW - 4 * H }).fresh).toBe("warn");
    expect(by({ ...good, lastUpdateAt: NOW - 13 * H }).fresh).toBe("bad");
    expect(by({ ...good, lastUpdateAt: 0 }).fresh).toBe("bad");
  });

  test("no widgets placed is a hint, and there is no freshness to judge", () => {
    const r = by({ ...good, count: 0, lastUpdateAt: 0 });
    expect(r.widgets).toBe("warn");
    expect("fresh" in r).toBe(false);
  });

  test("battery and notifications are warnings, never errors", () => {
    const r = by({ ...good, batteryUnrestricted: false, notificationsGranted: false });
    expect(r.battery).toBe("warn");
    expect(r.notifications).toBe("warn");
    expect(overall(assess({ ...good, batteryUnrestricted: false }, NOW))).toBe("warn");
  });

  test("the unused-app pause is a warning that appears only when it is on", () => {
    expect("unused" in by(good)).toBe(false);
    expect(by({ ...good, pausedWhenUnused: true }).unused).toBe("warn");
  });

  test("the autostart hint only appears on makers that need it", () => {
    expect("autostart" in by(good)).toBe(false);
    expect(by({ ...good, manufacturer: "Xiaomi" }).autostart).toBe("warn");
    expect(needsAutostart("poco")).toBe(true);
    expect(needsAutostart("google")).toBe(false);
  });

  test("a clock a little ahead of the file is not negative", () => {
    expect(
      assess({ ...good, lastUpdateAt: NOW + 5 * MIN }, NOW).find((x) => x.check === "fresh")?.value,
    ).toBe("0 min");
  });
});

test("ago is coarse", () => {
  expect(ago(30 * MIN)).toBe("30 min");
  expect(ago(3 * H)).toBe("3 h");
  expect(ago(72 * H)).toBe("3 d");
});
