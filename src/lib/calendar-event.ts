import type { WeatherResponse } from "./weather-api";
import { findTodayRainWindow, rainNounFor } from "./rain-window";
import type { Strings } from "./i18n";

/** A calendar entry for the day's rain, so it sits next to the rest of the plans. */
export type CalendarEvent = {
  title: string;
  /** Epoch ms. */
  start: number;
  end: number;
  notes: string;
};

/** A place's local "2026-12-16T17:00" as an epoch, given the place's offset from UTC in seconds. */
export function localIsoToEpoch(iso: string, offsetSeconds: number): number {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(iso);
  if (!m) return NaN;
  return Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5]) - offsetSeconds * 1000;
}

/** The rain still to come today as an event, or null when there is none (or it is already falling). */
export function rainEvent(data: WeatherResponse, t: Strings): CalendarEvent | null {
  const w = findTodayRainWindow(data);
  if (!w || w.ongoing) return null;
  const offset = data.utc_offset_seconds ?? 0;
  const date = data.current.time.slice(0, 10);
  const start = localIsoToEpoch(`${date}T${w.start}`, offset);
  if (!Number.isFinite(start)) return null;
  const endClock = w.end === null || w.end === "24:00" ? null : w.end;
  const end = endClock ? localIsoToEpoch(`${date}T${endClock}`, offset) : start + 2 * 3_600_000;
  const noun = rainNounFor(w.kind, w.peakMm, t);
  return {
    title: noun,
    start,
    end: Number.isFinite(end) && end > start ? end : start + 3_600_000,
    notes: "Homebrew Weather",
  };
}

const pad = (n: number) => String(n).padStart(2, "0");
const utcStamp = (ms: number) => {
  const d = new Date(ms);
  return `${d.getUTCFullYear()}${pad(d.getUTCMonth() + 1)}${pad(d.getUTCDate())}T${pad(d.getUTCHours())}${pad(d.getUTCMinutes())}00Z`;
};
const esc = (s: string) =>
  s.replace(/\\/g, "\\\\").replace(/;/g, "\\;").replace(/,/g, "\\,").replace(/\n/g, "\\n");

/** The event as an iCalendar file (RFC 5545), for the browser's download. */
export function toIcs(e: CalendarEvent, nowMs = Date.now()): string {
  return [
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//Homebrew Weather//EN",
    "BEGIN:VEVENT",
    `UID:${e.start}-hbw@homebrew-weather`,
    `DTSTAMP:${utcStamp(nowMs)}`,
    `DTSTART:${utcStamp(e.start)}`,
    `DTEND:${utcStamp(e.end)}`,
    `SUMMARY:${esc(e.title)}`,
    `DESCRIPTION:${esc(e.notes)}`,
    "END:VEVENT",
    "END:VCALENDAR",
    "",
  ].join("\r\n");
}
