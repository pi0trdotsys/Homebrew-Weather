import { describe, expect, test } from "bun:test";
import { localIsoToEpoch, toIcs } from "./calendar-event";

describe("calendar event", () => {
  test("a local time becomes the right instant", () => {
    // 17:00 in Warsaw in winter (UTC+1) is 16:00 UTC
    expect(localIsoToEpoch("2026-12-16T17:00", 3600)).toBe(Date.UTC(2026, 11, 16, 16, 0));
    expect(localIsoToEpoch("nonsense", 0)).toBeNaN();
  });

  test("the file is a valid calendar with the escaped title", () => {
    const start = Date.UTC(2026, 11, 16, 16, 0);
    const ics = toIcs(
      { title: "rain, heavy; maybe", start, end: start + 3_600_000, notes: "x" },
      Date.UTC(2026, 11, 16, 8, 0),
    );
    expect(ics.startsWith("BEGIN:VCALENDAR\r\n")).toBe(true);
    expect(ics).toContain("DTSTART:20261216T160000Z");
    expect(ics).toContain("DTEND:20261216T170000Z");
    expect(ics).toContain("SUMMARY:rain\\, heavy\\; maybe");
    expect(ics.endsWith("END:VCALENDAR\r\n")).toBe(true);
  });
});
