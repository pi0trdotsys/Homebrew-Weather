import { Preferences } from "@capacitor/preferences";

// Shared settings store. Backed by @capacitor/preferences — on web this is a
// thin wrapper over localStorage (group "CapacitorStorage"), on Android it's
// a real SharedPreferences file of the same name. The native widget/worker
// (android/app/.../WeatherWorker.kt) reads these exact keys directly from
// that SharedPreferences file, so key names and string encodings here are a
// contract with the native side — don't rename without updating both.
export type RefreshInterval = 15 | 30 | 60 | 180 | 360;

export const REFRESH_INTERVAL_KEY = "brew-wx:interval";
export const COORDS_KEY = "brew-wx:coords";

/**
 * A place. `live` marks a position that came from the device (the "locate"
 * button, or a widget that follows the phone's location) rather than a city
 * someone chose: it is where you happen to be, not a favourite, so the saved
 * list gives all such places ONE shared slot (see [withCity]). Entries stored
 * before the flag existed have none, and are ordinary fixed cities.
 */
export type Coords = { lat: number; lon: number; name: string; live?: boolean };

export async function loadCoords(): Promise<Coords | null> {
  const { value } = await Preferences.get({ key: COORDS_KEY });
  if (!value) return null;
  try {
    return JSON.parse(value) as Coords;
  } catch {
    return null;
  }
}

export async function saveCoords(coords: Coords): Promise<void> {
  await Preferences.set({ key: COORDS_KEY, value: JSON.stringify(coords) });
}

// Saved cities, most recently used first. The app used to remember exactly
// one location, although every widget has its own city — so checking another
// place meant searching for it again each time.
export const CITIES_KEY = "brew-wx:cities";
export const MAX_CITIES = 8;

export async function loadCities(): Promise<Coords[]> {
  const { value } = await Preferences.get({ key: CITIES_KEY });
  if (!value) return [];
  try {
    const list = JSON.parse(value) as Coords[];
    return Array.isArray(list)
      ? list.filter((c) => c && Number.isFinite(c.lat) && Number.isFinite(c.lon))
      : [];
  } catch {
    return [];
  }
}

export async function saveCities(cities: Coords[]): Promise<void> {
  await Preferences.set({ key: CITIES_KEY, value: JSON.stringify(cities.slice(0, MAX_CITIES)) });
}

/**
 * Whether two entries are the same place — the mirror of the native rule:
 * two live entries always are (there is only one "where I am"), a live and a
 * fixed one never are (a favourite is not "here" just because you are
 * standing next to it), and two fixed ones are within ~1 km of each other.
 */
export const sameCity = (a: Coords, b: Coords) => {
  if (a.live && b.live) return true;
  if (a.live || b.live) return false;
  return Math.abs(a.lat - b.lat) < 0.01 && Math.abs(a.lon - b.lon) < 0.01;
};

/**
 * [c] added to [list], or refreshed in it.
 *
 * - A city already in the list keeps its position and just takes the new
 *   name and coordinates. Moving it to the front used to reorder the chips
 *   under your finger every time you tapped one.
 * - A live city takes the place of the existing live entry, in place — it
 *   occupies one slot however far you wander — or goes to the front if there
 *   is none yet.
 * - Any other new city goes to the front.
 *
 * The list is capped at [MAX_CITIES], dropping from the end, so the entry that
 * was just added is never the one that is evicted.
 */
export function withCity(list: Coords[], c: Coords): Coords[] {
  const at = list.findIndex((x) => sameCity(x, c));
  if (at < 0) return [c, ...list].slice(0, MAX_CITIES);
  const next: Coords[] = [];
  list.forEach((x, i) => {
    if (i === at) next.push(c);
    else if (!sameCity(x, c)) next.push(x); // a stored duplicate of the same place goes
  });
  // Over the cap (a list stored before the cap, or by an older version): drop
  // from the end, but never the entry that was just refreshed.
  while (next.length > MAX_CITIES) {
    let drop = next.length - 1;
    if (next[drop] === c) drop--;
    next.splice(drop, 1);
  }
  return next;
}

// A day to open on, written by the Android side when a widget's day column is
// tapped (MainActivity.FOCUS_DAY_KEY). Read once on boot, then cleared.
export const FOCUS_DAY_KEY = "brew-wx:focus-day";

export async function takeFocusDay(): Promise<string | null> {
  const { value } = await Preferences.get({ key: FOCUS_DAY_KEY });
  if (value) await Preferences.remove({ key: FOCUS_DAY_KEY });
  return value && /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : null;
}

export type NotificationSettings = {
  rainEnabled: boolean;
  highEnabled: boolean;
  highThreshold: number; // °C
  lowEnabled: boolean;
  lowThreshold: number; // °C
  swingEnabled: boolean;
  swingThreshold: number; // °C, |today.max - yesterday.max| or day-to-day delta
  aqiEnabled: boolean;
  aqiThreshold: number; // US AQI (0-500), notify when crossed
  uvEnabled: boolean;
  uvThreshold: number; // UV index (daily max)
  gustEnabled: boolean;
  gustThreshold: number; // km/h
  // High pollen goes into the morning brief and onto the widget (Europe only:
  // the air-quality model has no pollen elsewhere).
  pollenEnabled: boolean;
  // Storm, hail, gale and extreme heat, derived from the forecast. Always sent
  // immediately — never folded into the brief.
  severeEnabled: boolean;
  // The temperature as a small number in the status bar (an ongoing, silent
  // notification; swiping it away switches this off). Off by default: it is permanent.
  statusBarTempEnabled: boolean;
  // A countdown to the rain ("rain in 10 min", ticking), from an hour before it
  // starts until it stops. On Android 16+ it is a live update with a status bar chip.
  liveRainEnabled: boolean;
  // One morning summary instead of separate high/low/swing/AQI alerts; the
  // thresholds above then decide what the brief mentions (MorningBrief.kt).
  briefEnabled: boolean;
  briefHour: number; // local hour, 0-23
  // Tomorrow in one line, in the evening (EveningPreview in MorningBrief.kt).
  // Off by default: a new notification nobody has asked for yet.
  eveningEnabled: boolean;
  eveningHour: number; // local hour, 0-23
  // What the widget may say beyond the weather itself (all read by the native side).
  // Today against the usual for the date, and the first frost of the season.
  climateEnabled: boolean;
  // The air index of the nearest state monitoring station (GIOŚ; Poland only).
  smogEnabled: boolean;
  // A notification when that station calls the air bad, October to April (once a day).
  smogAlertEnabled: boolean;
  // The evening before a night below zero: "frost tomorrow morning".
  frostAlertEnabled: boolean;
  // The evening before a day at or above the high-temperature threshold.
  heatTomorrowEnabled: boolean;
  // The evening before a day with gusts at or above the gust threshold.
  windTomorrowEnabled: boolean;
  // The evening before a day with a thunderstorm in the forecast.
  stormTomorrowEnabled: boolean;
  // Wet roads about to freeze.
  blackIceEnabled: boolean;
  // Thick fog this morning.
  fogAlertEnabled: boolean;
  // The pollen kinds to hear about each morning: a bitmask, bit 0 alder, 1 birch, 2 grass, 3 mugwort, 4 olive, 5 ragweed; 0 none.
  pollenAllergens: number;
  // A morning "good washing weather" reminder.
  laundryReminderEnabled: boolean;
  // Quiet hours: the day's alerts wait out a night window (rain, storms and warnings still ring).
  quietEnabled: boolean;
  quietFrom: number; // local hour, 0-23
  quietTo: number; // local hour, 0-23
  // A rain heads-up from the radar itself; off unless chosen (it asks RainViewer for the area around the place).
  radarAlertEnabled: boolean;
  // From which station level the alert goes out: 3 moderate, 4 bad, 5 very bad.
  smogAlertLevel: number;
  // Full and new moon, and a clear dark night worth looking up at.
  nightSkyEnabled: boolean;
  // The best window of the day for an activity: 0 off, 1 run, 2 bike, 3 laundry.
  activity: number;
  // A warning timed to the user's trip: when it starts, how long, weekdays only.
  commuteEnabled: boolean;
  commuteHour: number; // local hour, 0-23
  commuteHours: number; // 1-6
  commuteWeekdays: boolean;
  // A second trip, the way back, at its own hour (same length and days).
  commuteBackEnabled: boolean;
  commuteBackHour: number; // local hour, 0-23
};

export const DEFAULT_NOTIFICATION_SETTINGS: NotificationSettings = {
  rainEnabled: true,
  highEnabled: true,
  highThreshold: 30,
  lowEnabled: true,
  lowThreshold: 0,
  swingEnabled: true,
  swingThreshold: 8,
  aqiEnabled: true,
  aqiThreshold: 100,
  uvEnabled: true,
  uvThreshold: 8,
  gustEnabled: true,
  gustThreshold: 60,
  pollenEnabled: true,
  severeEnabled: true,
  statusBarTempEnabled: false,
  liveRainEnabled: true,
  briefEnabled: true,
  briefHour: 7,
  eveningEnabled: false,
  eveningHour: 20,
  climateEnabled: true,
  smogEnabled: true,
  smogAlertEnabled: true,
  frostAlertEnabled: true,
  heatTomorrowEnabled: true,
  windTomorrowEnabled: true,
  stormTomorrowEnabled: true,
  blackIceEnabled: true,
  fogAlertEnabled: true,
  pollenAllergens: 0,
  laundryReminderEnabled: false,
  quietEnabled: false,
  quietFrom: 22,
  quietTo: 7,
  radarAlertEnabled: false,
  smogAlertLevel: 4,
  nightSkyEnabled: true,
  activity: 0,
  commuteEnabled: false,
  commuteHour: 7,
  commuteHours: 2,
  commuteWeekdays: true,
  commuteBackEnabled: false,
  commuteBackHour: 16,
};

const NOTIF_KEYS: Record<keyof NotificationSettings, string> = {
  rainEnabled: "settings:notif-rain-enabled",
  highEnabled: "settings:notif-high-enabled",
  highThreshold: "settings:notif-high-threshold",
  lowEnabled: "settings:notif-low-enabled",
  lowThreshold: "settings:notif-low-threshold",
  swingEnabled: "settings:notif-swing-enabled",
  swingThreshold: "settings:notif-swing-threshold",
  aqiEnabled: "settings:notif-aqi-enabled",
  aqiThreshold: "settings:notif-aqi-threshold",
  uvEnabled: "settings:notif-uv-enabled",
  uvThreshold: "settings:notif-uv-threshold",
  gustEnabled: "settings:notif-gust-enabled",
  gustThreshold: "settings:notif-gust-threshold",
  pollenEnabled: "settings:notif-pollen-enabled",
  severeEnabled: "settings:notif-severe-enabled",
  statusBarTempEnabled: "settings:statusbar-temp-enabled",
  liveRainEnabled: "settings:live-rain-enabled",
  briefEnabled: "settings:brief-enabled",
  briefHour: "settings:brief-hour",
  eveningEnabled: "settings:evening-enabled",
  eveningHour: "settings:evening-hour",
  climateEnabled: "settings:climate-enabled",
  smogEnabled: "settings:smog-enabled",
  smogAlertEnabled: "settings:notif-smog-enabled",
  frostAlertEnabled: "settings:notif-frost-enabled",
  heatTomorrowEnabled: "settings:notif-heat-tomorrow-enabled",
  windTomorrowEnabled: "settings:notif-wind-tomorrow-enabled",
  stormTomorrowEnabled: "settings:notif-storm-tomorrow-enabled",
  blackIceEnabled: "settings:notif-ice-enabled",
  fogAlertEnabled: "settings:notif-fog-enabled",
  pollenAllergens: "settings:pollen-allergens",
  laundryReminderEnabled: "settings:notif-laundry-enabled",
  quietEnabled: "settings:quiet-enabled",
  quietFrom: "settings:quiet-from",
  quietTo: "settings:quiet-to",
  radarAlertEnabled: "settings:notif-radar-enabled",
  smogAlertLevel: "settings:notif-smog-level",
  nightSkyEnabled: "settings:night-sky-enabled",
  activity: "settings:activity",
  commuteEnabled: "settings:commute-enabled",
  commuteHour: "settings:commute-hour",
  commuteHours: "settings:commute-hours",
  commuteWeekdays: "settings:commute-weekdays",
  commuteBackEnabled: "settings:commute-back-enabled",
  commuteBackHour: "settings:commute-back-hour",
};

// The app's voice, applied to the widget footer, notifications and the
// dashboard joke (Tone.kt on the native side reads this same key). "rude" is
// what the app did before this setting existed, so it stays the default.
export type Tone = "clean" | "sigma" | "rude";
export const TONE_KEY = "settings:tone";
export const DEFAULT_TONE: Tone = "rude";

export async function loadTone(): Promise<Tone> {
  const { value } = await Preferences.get({ key: TONE_KEY });
  return value === "clean" || value === "sigma" || value === "rude" ? value : DEFAULT_TONE;
}

export async function saveTone(tone: Tone): Promise<void> {
  await Preferences.set({ key: TONE_KEY, value: tone });
}

// What the footer line shows — on the dashboard and on the widget (the native
// side reads this same key). A joke is what the app always showed, so it stays
// the default.
export type FooterSource = "joke" | "wellbeing" | "history";
export const FOOTER_SOURCE_KEY = "settings:footer-source";
export const DEFAULT_FOOTER_SOURCE: FooterSource = "joke";

export async function loadFooterSource(): Promise<FooterSource> {
  const { value } = await Preferences.get({ key: FOOTER_SOURCE_KEY });
  return value === "joke" || value === "wellbeing" || value === "history"
    ? value
    : DEFAULT_FOOTER_SOURCE;
}

export async function saveFooterSource(source: FooterSource): Promise<void> {
  await Preferences.set({ key: FOOTER_SOURCE_KEY, value: source });
}

// High contrast: brighter secondary text, less glow. The widget reads the same
// key ("true"/"false"). `null` = never chosen, in which case the system's own
// "more contrast" preference decides (see contrast.ts).
export const HIGH_CONTRAST_KEY = "settings:high-contrast";

export async function loadHighContrastChoice(): Promise<boolean | null> {
  const { value } = await Preferences.get({ key: HIGH_CONTRAST_KEY });
  return value === "true" ? true : value === "false" ? false : null;
}

export async function saveHighContrast(on: boolean): Promise<void> {
  await Preferences.set({ key: HIGH_CONTRAST_KEY, value: String(on) });
}

// The 4x1 strip says one sentence in big type ("take an umbrella, rain around 17") instead of a row of numbers.
// Off unless switched on; the widget reads the same key ("true"/"false").
export const STRIP_ONE_THING_KEY = "settings:strip-one-thing";

export async function loadStripOneThing(): Promise<boolean> {
  const { value } = await Preferences.get({ key: STRIP_ONE_THING_KEY });
  return value === "true";
}

export async function saveStripOneThing(on: boolean): Promise<void> {
  await Preferences.set({ key: STRIP_ONE_THING_KEY, value: String(on) });
}

// A few flakes in winter and leaves in autumn on a calm live background. On unless switched off; the widget reads the same key.
export const SEASONAL_SCENE_KEY = "settings:seasonal-scene";

export async function loadSeasonalScene(): Promise<boolean> {
  const { value } = await Preferences.get({ key: SEASONAL_SCENE_KEY });
  return value !== "false";
}

export async function saveSeasonalScene(on: boolean): Promise<void> {
  await Preferences.set({ key: SEASONAL_SCENE_KEY, value: String(on) });
}

// The retro screen on the widget: scan lines, a darker rim and rounded corners over everything. Off unless switched on, and
// never drawn in high-contrast mode. The widget reads the same key ("true"/"false").
export const CRT_KEY = "settings:crt";

export async function loadCrt(): Promise<boolean> {
  const { value } = await Preferences.get({ key: CRT_KEY });
  return value === "true";
}

export async function saveCrt(on: boolean): Promise<void> {
  await Preferences.set({ key: CRT_KEY, value: String(on) });
}

// The "city map" behind the dashboard's temperature: terrain contours, or a
// skyline on flat land (CityBackdrop.tsx). Stored as "true"/"false"; on unless
// switched off. The widget has its own per-widget background setting.
export const APP_BACKDROP_KEY = "settings:app-backdrop";
export const DEFAULT_APP_BACKDROP = true;

export async function loadAppBackdrop(): Promise<boolean> {
  const { value } = await Preferences.get({ key: APP_BACKDROP_KEY });
  return value === "true" ? true : value === "false" ? false : DEFAULT_APP_BACKDROP;
}

export async function saveAppBackdrop(on: boolean): Promise<void> {
  await Preferences.set({ key: APP_BACKDROP_KEY, value: String(on) });
}

export async function loadRefreshInterval(): Promise<RefreshInterval> {
  const { value } = await Preferences.get({ key: REFRESH_INTERVAL_KEY });
  const n = Number(value);
  return ([15, 30, 60, 180, 360] as const).includes(n as RefreshInterval)
    ? (n as RefreshInterval)
    : 30;
}

export async function saveRefreshInterval(v: RefreshInterval): Promise<void> {
  await Preferences.set({ key: REFRESH_INTERVAL_KEY, value: String(v) });
}

export async function loadNotificationSettings(): Promise<NotificationSettings> {
  const entries = await Promise.all(
    (Object.keys(NOTIF_KEYS) as Array<keyof NotificationSettings>).map(async (field) => {
      const { value } = await Preferences.get({ key: NOTIF_KEYS[field] });
      return [field, value] as const;
    }),
  );
  const result = { ...DEFAULT_NOTIFICATION_SETTINGS };
  for (const [field, raw] of entries) {
    if (raw == null) continue;
    if (typeof DEFAULT_NOTIFICATION_SETTINGS[field] === "boolean") {
      (result[field] as boolean) = raw === "true";
    } else {
      const n = Number(raw);
      if (!Number.isNaN(n)) (result[field] as number) = n;
    }
  }
  return result;
}

export async function saveNotificationSettings(s: NotificationSettings): Promise<void> {
  await Promise.all(
    (Object.keys(NOTIF_KEYS) as Array<keyof NotificationSettings>).map((field) =>
      Preferences.set({ key: NOTIF_KEYS[field], value: String(s[field]) }),
    ),
  );
}

// Looking for new versions of the app now and then (the native side reads the same key:
// WidgetPrefs.kt's CapacitorStorage.updateCheckEnabled). On unless the user turns it off.
export const UPDATE_CHECK_KEY = "settings:update-check-enabled";

export async function loadUpdateCheck(): Promise<boolean> {
  const { value } = await Preferences.get({ key: UPDATE_CHECK_KEY });
  return value == null ? true : value === "true";
}

export async function saveUpdateCheck(on: boolean): Promise<void> {
  await Preferences.set({ key: UPDATE_CHECK_KEY, value: String(on) });
}
