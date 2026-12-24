import {
  createContext,
  createElement,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { Preferences } from "@capacitor/preferences";

// One language for the whole app — this dashboard, the widget and the
// notifications. Stored under `settings:lang`, the key the native side reads
// (Lang.kt). Unset, it follows the device: Polish on a Polish phone or
// browser, English anywhere else.
//
// Terminal decoration ("$ weather --forecast 7", "./settings", "grep") stays
// as it is in both languages — it's the app's costume, not its sentences.

export type Lang = "pl" | "en";
export const LANG_KEY = "settings:lang";

export function deviceLang(): Lang {
  if (typeof navigator === "undefined") return "en";
  return navigator.language?.toLowerCase().startsWith("pl") ? "pl" : "en";
}

export async function loadLang(): Promise<Lang> {
  const { value } = await Preferences.get({ key: LANG_KEY });
  return value === "pl" || value === "en" ? value : deviceLang();
}

export async function saveLang(lang: Lang): Promise<void> {
  await Preferences.set({ key: LANG_KEY, value: lang });
}

type RainKind = "rain" | "snow" | "thunder";
type UvBand = import("./conditions").UvBand;
type SevereKind = import("./severe-weather").SevereKind;

/**
 * A precipitation amount: below 10 mm one decimal ("0,2 mm" in Polish, "0.2 mm"
 * in English), from 10 mm a whole number ("12 mm"). Returns "" below 0.1 mm
 * (and for missing/NaN) — an amount that small isn't worth showing, so callers
 * can simply skip a falsy result. The native side formats the same way.
 */
export function formatMm(mm: number | undefined | null, lang: Lang): string {
  if (mm == null || !Number.isFinite(mm) || mm < 0.1) return "";
  const tenth = Math.round(mm * 10) / 10;
  const n = tenth < 10 ? tenth.toFixed(1) : String(Math.round(mm));
  return `${lang === "pl" ? n.replace(".", ",") : n} mm`;
}

const EN = {
  // dashboard
  geoError: (msg: string) => `${msg}. Try [locate()] again or grep a city above.`,
  locating: "polling GPS…",
  locateBtn: "[ locate() ]",
  locatingBtn: "locating…",
  searchPlaceholder: "search city_",
  fetchFailed: (msg: string) => `fetch failed: ${msg}`,
  footer: "weather via open-meteo · no cookies · no tracking · brewed with ♥ in the terminal",
  savedCities: "saved",
  removeCity: (name: string) => `remove ${name}`,
  // first launch
  welcomeTitle: "Where should the forecast be for?",
  welcomeBody:
    "Type a city — or let the app use your location. It asks for permission only if you choose that.",
  useMyLocation: "[ use my location ]",
  // hero / status
  feelsLike: (t: number) => `feels like ${t}°`,
  online: "online",
  offline: "offline",
  servingCache: "serving saved forecast",
  staleRefreshing: "stale, refreshing",
  sync: "sync",
  every: (min: number) => `every ${min} min`,
  // rain
  rainNoun: { rain: "rain", snow: "snow", thunder: "thunderstorm" } as Record<RainKind, string>,
  rainOngoing: { rain: "raining", snow: "snowing", thunder: "storming" } as Record<
    RainKind,
    string
  >,
  rainIntensity: { drizzle: "drizzle", heavy: "downpour" } as Record<"drizzle" | "heavy", string>,
  rainOngoingIntensity: { drizzle: "drizzling", heavy: "pouring" } as Record<
    "drizzle" | "heavy",
    string
  >,
  rainEasing: (verb: string, end: string) => `${verb}, easing off around ${end}`,
  rainNoEnd: (verb: string) => `${verb}, no end in sight`,
  rainWithinHourUntil: (noun: string, end: string) => `${noun} within the hour, until about ${end}`,
  rainWithinHour: (noun: string) => `${noun} within the hour`,
  rainFromUntil: (noun: string, start: string, end: string) =>
    `${noun} from ${start} until about ${end}`,
  rainFrom: (noun: string, start: string) => `${noun} from ${start}`,
  // Rain by the minute (rain-nowcast.ts): minutes are already rounded for speech.
  rainInMinutes: (min: number) => `rain in about ${min} min`,
  rainAnyMinute: "rain any minute",
  rainStopsInMinutes: (min: number) => `raining, easing off in about ${min} min`,
  rainStopsAnyMinute: "raining, easing off any minute",
  rainRange: (noun: string, start: string, end: string) => `${noun} ${start}–${end}`,
  againLater: ", again later",
  bandMax: (p: number) => `max ${p}%`,
  // the 24-hour chart (HourlyChart)
  chartTitle: "Temperature and rain, hour by hour",
  chartDry: "no rain in sight",
  chartSummary: (lo: number, hi: number, rain: string | null) =>
    `From ${lo}° to ${hi}°. ${rain ?? "No rain expected."}`,
  chartHint:
    "Left and right arrow keys move between hours; Home and End jump to the first and the last.",
  chartCols: {
    hour: "Hour",
    temp: "Temperature",
    sky: "Sky",
    rain: "Rain",
    chance: "Chance",
  },
  chartSelected: (time: string, temp: number, sky: string, mm: string, pop: number) =>
    `${time}, ${temp}°, ${sky}${mm ? `, ${mm}` : ""}, ${pop}% chance of rain`,
  chartChance: (p: number) => `${p}% chance`,
  chartSunrise: (at: string) => `sunrise ${at}`,
  chartSunset: (at: string) => `sunset ${at}`,
  loadingForecast: "Loading forecast",
  // days
  today: "today",
  tomorrow: "tomorrow",
  dow: ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"],
  dayHours: "hours",
  close: "[ close ]",
  noRainThatDay: "no likely rain that day",
  // terminal details
  tFeels: "feels",
  tWind: "wind",
  tHumidity: "humidity",
  tPressure: "pressure",
  tSunrise: "sunrise",
  tSunset: "sunset",
  tUv: "uv index",
  tGusts: "gusts",
  tPrecip: "precip",
  // UV, gusts, severe weather
  uvBands: {
    low: "low",
    moderate: "moderate",
    high: "high",
    veryHigh: "very high",
    extreme: "extreme",
  } as Record<UvBand, string>,
  uvNotable: (uv: number, band: string) => `UV ${uv} · ${band}`,
  gustsNotable: (kmh: number) => `gusts up to ${kmh} km/h`,
  dayUv: (uv: number) => `UV ${uv}`,
  dayGusts: (kmh: number) => `gusts ${kmh} km/h`,
  severeTitle: {
    hail: "Hail",
    storm: "Thunderstorm",
    wind: "Strong wind",
    heat: "Extreme heat",
  } as Record<SevereKind, string>,
  severeWind: (peak: number) => `gusts up to ${peak} km/h`,
  severeHeat: (peak: number) => `up to ${peak}°C`,
  severeNow: "now",
  severeIn: (h: number) => `in about ${h} h`,
  severeNote: "// derived from the forecast — not an official warning",
  // settings
  refresh: "REFRESH",
  refreshLabel: "auto-refresh interval (app + home-screen widget)",
  notifications: "NOTIFICATIONS",
  rainSoon: "rain — a heads-up before it starts, and when a long spell is about to stop",
  briefToggle: "morning brief — one summary instead of separate alerts",
  from: "↳ from",
  briefOn: "// the brief is on: the thresholds below decide what it mentions",
  briefOff: "// the brief is off: each threshold below sends its own alert",
  eveningToggle: "evening preview — tomorrow in one line",
  signalsSection: "SIGNALS",
  climateToggle: 'versus usual — "7° warmer than usual", first frost of the season',
  smogToggle: "air from the nearest state station (Poland)",
  smogAlertToggle: "smog alert — when the station calls the air bad (October to April)",
  nightSkyToggle: "night sky — full and new moon, clear dark nights",
  activityLabel: "good window today for",
  activityNames: ["nothing", "running", "cycling", "drying laundry"],
  commuteToggle: "warn me about rain on my way",
  commuteHoursLabel: "↳ trip takes",
  commuteWeekdaysToggle: "↳ weekdays only",
  commuteBackToggle: "↳ also on the way back",
  commuteBackFrom: "↳ way back, from",
  signalsNote:
    "// shown on the widget only when they say something: bad air, a big departure from normal, a moon worth a look",
  high: "high temperature",
  low: "low temperature",
  swing: "big day-to-day swing",
  air: "air quality",
  uvToggle: "UV index — strong sun",
  uvThreshold: "↳ UV threshold",
  gustToggle: "wind gusts — strong wind",
  gustThreshold: "↳ gusts from",
  severeToggle: "severe weather — storm, hail, gale, heat",
  pollenToggle: "pollen — high counts",
  pollenNote:
    "// high pollen goes into the morning brief and onto the widget — data for Europe only",
  uvGustNote:
    "// UV and gusts go into the morning brief; with the brief off, each is its own alert",
  updateSection: "updates",
  updateToggle: "check for new versions and notify",
  updateNote:
    "// asks GitHub's public list of releases, at most twice a day, also when the app is closed; nothing about you or your phone is sent",
  updateNoNotes: "// no description of the changes",
  updateNotifyOff: "// to hear about a new version, allow notifications",
  updateNotifyAllow: "[ allow ]",
  updateNotifyRefused: "// Android does not let the app notify; you can change it in its settings",
  updateNotifySettings: "[ open settings ]",
  updateOffer: "the app can notify you when a new version is out, with the list of changes",
  updateCurrent: (v: string) => `installed: ${v}`,
  updateChecked: (when: string) => `last checked: ${when}`,
  updateUpToDate: "// you are up to date",
  updateChecking: "checking…",
  updateAvailable: (v: string, size: string) => `// new version ${v}${size ? ` (${size})` : ""}`,
  updateCheckNow: "[ check now ]",
  updateInstall: "[ download and install ]",
  updateNeedsPermission:
    "// allow “install unknown apps” for Homebrew Weather on the screen that just opened, then come back and tap again",
  updateDownloading: (pct: string) => `downloading… ${pct}`,
  updateVerifying: "checking the download…",
  updateInstalling: "handing it to Android…",
  updateConfirm: "// confirm the update in the dialog Android shows",
  updateDone: "// updated: the app restarts",
  updateFailed: (detail: string) => `// the update failed: ${detail}`,
  updateError: (msg: string) => `// could not check: ${msg}`,
  updateOffNote: "// checking is off; the button above still works",
  updateBanner: (v: string) => `new version ${v} is out`,
  updateBannerLink: "[ update ]",
  updateDismiss: "dismiss",
  statusTempToggle: "temperature in the status bar",
  statusTempNote:
    "// a small number in the status bar, in the pixel font; swipe it away to switch it off",
  liveRainToggle: "rain countdown",
  liveRainNote:
    '// "rain in 10 min", ticking down from an hour before the rain until it stops (Android 16+: a chip in the status bar)',
  widgetAdd1x1: "[ add 1×1 ]",
  widgetAdd4x1: "[ add 4×1 ]",
  severeSettingsNote:
    "// severe warnings are always sent immediately, brief or not — in Poland they also include the official IMGW warnings",
  threshold: "↳ threshold",
  minDelta: "↳ min. delta",
  aqiThreshold: "↳ AQI threshold",
  testNotifications: "[ send test notifications ]",
  testSending: "sending…",
  testSent: (n: number) => `// sent ${n} — check the notification shade`,
  testNoPermission: "// notifications are blocked for this app — allow them in system settings",
  testFailed: (msg: string) => `// couldn't send: ${msg}`,
  testWebOnly: "// notifications come from the Android app; this is the browser version",
  permissionAsked: "// notifications need permission — allow it in the prompt",
  tone: "TONE",
  toneHints: {
    clean: "wry but polite footer, plain notifications",
    sigma: "sigma footer, plain notifications",
    rude: "sigma footer, deliberately crude notifications",
  } as Record<"clean" | "sigma" | "rude", string>,
  toneApplies: "widget, notifications and this dashboard",
  footerSource: "FOOTER",
  footerSourceNames: { joke: "joke", wellbeing: "well-being", history: "on this day" } as Record<
    "joke" | "wellbeing" | "history",
    string
  >,
  footerSourceHints: {
    joke: "a one-liner in the tone above",
    wellbeing: "an everyday tip that follows the weather",
    history: "an event from today's date, fetched from wikipedia",
  } as Record<"joke" | "wellbeing" | "history", string>,
  footerSourceApplies: "widget and this dashboard",
  wikipedia: "wikipedia",
  widgetSection: "HOME-SCREEN WIDGET",
  widgetAdd: "[ add widget ]",
  widgetAdding: "asking the launcher…",
  widgetConfirm: "// confirm on your home screen",
  widgetNotAdded: "// the launcher didn't take the request — long-press the home screen instead",
  widgetManualHint: "// long-press the home screen → Widgets → Homebrew Weather",
  widgetPrompt: "no widget on your home screen yet",
  widgetDismiss: "dismiss",
  displaySection: "DISPLAY",
  contrastToggle: "high contrast",
  contrastHint: "// brighter secondary text, less glow and scanlines — the widget follows too",
  backdropToggle: "city map backdrop",
  backdropHint: "// terrain contours — or a skyline on flat land — faintly behind the temperature",
  language: "LANGUAGE",
  languageHint: "// the whole app: dashboard, widget and notifications",
  nativeNote1: "// on Android these are read directly by the home-screen widget's",
  nativeNote2: "// background worker — no need to open the app for alerts to fire.",
  // about
  aboutName: "homebrew-weather — pixel-art weather forecast for developers",
  aboutSynopsis:
    "A tiny weather app styled like a 1980s phosphor CRT terminal: 16×16 hand-drawn pixel icons, a joke for every condition, and a home-screen widget that speaks up only when the sky has something to say.",
  aboutData1: "Weather + city search:",
  aboutData2:
    "— free, no key, no tracking. Your location, if you share it, goes to Open-Meteo as coordinates; the place name comes from your phone (in the browser: OpenStreetMap).",
  aboutHosts:
    'Open-Meteo (weather, air quality, pollen, climate normals, city search), GIOŚ (smog), IMGW (warnings), RainViewer (radar), OpenStreetMap (map tiles; Nominatim turns coordinates into a place name or a Polish county, widget and browser only), Wikipedia ("on this day"), GitHub (new versions). Coordinates go to the weather, air and radar services and, rounded to about 5 km, to Nominatim; the others get no location. No account, no ads, no analytics.',
  aboutBugs: "// TODO: teach it to make coffee",
  radarUsePoint: "forecast here",
  radarTapHint: "// tap the map to look at the weather anywhere on it",
  seasonalToggle: "seasons on the live background: flakes, leaves",
  radarAlertToggle:
    "rain and heavy downpours from the radar — a second opinion next to the forecast",
  radarAlertHint:
    "// uses how the rain moved in the last 20 minutes; RainViewer sees roughly where you are",
  oneThingToggle: "4×1 strip: one sentence, big",
  oneThingHint:
    "// the most useful line of the day instead of numbers: a warning, rain, an umbrella, heat or frost",
  smogLevelLabel: "smog alert from level",
  smogLevelNames: ["moderate", "bad", "very bad"],
  backupTitle: "backup",
  backupPlaceholder: "export, then keep the text; on a new phone paste it here and import",
  backupExport: "export",
  backupImport: "import",
  backupCopied: "copied to clipboard",
  backupSelect: "select the text and copy it",
  backupBad: {
    json: "that is not a backup",
    format: "not a backup of this app",
    empty: "nothing to import",
  } as Record<string, string>,
  backupDone: (n: number) => `imported ${n} items`,
  backupNote: "// settings and saved places; no cloud copy, on purpose",
  diagTitle: "diagnostics",
  diagEmpty: "no failures recorded",
  diagCopy: "copy",
  diagCopied: "copied",
  diagClear: "clear",
  diagNote: "// kept on this phone only; addresses are cut to their host, so no place is in it",
  crtToggle: "retro screen on the widget",
  crtHint: "// scan lines, a darker rim, rounded corners; off in high contrast",
  // widget health
  healthTitle: "widget health",
  healthOverall: { ok: "all fine", warn: "could be better", bad: "not refreshing" },
  healthOpen: "open",
  healthCheck: {
    widgets: (_s: string, v?: string): string =>
      v === "0" ? "no widget placed yet" : `${v} widget(s) placed`,
    fresh: (s: string, v?: string): string =>
      s === "ok"
        ? `refreshed ${v} ago`
        : s === "warn"
          ? `last refresh ${v} ago, it should be every 30 minutes`
          : v
            ? `last refresh ${v} ago, the widget is stuck`
            : "never refreshed",
    battery: (s: string): string =>
      s === "ok"
        ? "battery: unrestricted"
        : "battery: Android may pause the refresh, set the app to unrestricted",
    notifications: (s: string): string =>
      s === "ok" ? "notifications allowed" : "notifications off, no alerts will come",
    unused: (): string =>
      'Android pauses apps you do not open for weeks: switch off "pause app activity if unused"',
    autostart: (): string => "your phone's maker has its own switch: allow autostart for this app",
  },
  // pollen timeline
  pollenTitle: "pollen today",
  accuracyTitle: "how the forecast did",
  accuracySummary: (hits: number, days: number, err: number) =>
    `the high was within 2° on ${hits} of ${days} days, off by ${err.toFixed(1)}° on average`,
  accuracyMin: (err: number) => `the low was off by ${err.toFixed(1)}° on average`,
  accuracyRain: (right: number, days: number) =>
    `rain or no rain: right on ${right} of ${days} days`,
  accuracyRainDay: "the rain call: right (✓) or wrong (✗)",
  weekendTitle: "the weekend",
  weekendNoWindow: "no good window",
  weekendActivity: { run: "run", bike: "ride", laundry: "laundry" },
  soundToggle: "terminal sounds (quiet clicks and an alert beep)",
  appThemeLabel: "app colour",
  appThemeNames: { green: "green", amber: "amber", cyan: "cyan", crimson: "crimson" },
  calendarButton: "add the rain to calendar",
  frostAlertToggle: "frost tomorrow morning — a warning the evening before",
  heatTomorrowToggle:
    "heat tomorrow — a warning the evening before (your high-temperature threshold)",
  windTomorrowToggle: "strong wind tomorrow — a warning the evening before (your gust threshold)",
  changelogTitle: "version history",
  changelogMore: "show all versions",
  changelogLess: "show fewer",
  stormTomorrowToggle: "storm tomorrow — a warning the evening before",
  quietToggle:
    "quiet hours — the day\u0027s alerts wait for the morning (rain, storms and warnings still ring)",
  fogToggle: "fog — a warning on a foggy morning",
  pollenAllergensLabel: "pollen alert each morning for: (none chosen, none sent)",
  yearTitle: "the year in weather",
  yearShow: "show the last 12 months",
  yearLoading: "reading the archive…",
  yearError: "could not read the archive",
  yearNote: "// asks Open-Meteo\u0027s archive for this place, only when you press the button",
  yearCardTitle: "MY YEAR",
  yearHottest: "hottest day",
  yearColdest: "coldest day",
  yearWettest: "wettest day",
  yearFrostDays: "days of frost",
  yearHotDays: "hot days (30°+)",
  yearRainyDays: "rainy days",
  yearTotalRain: "rain in all",
  yearFooter: (days: number) => `the last ${days} days`,
  yearWarmer: (d: string) => `${d}° warmer than the year before`,
  yearColder: (d: string) => `${d}° colder than the year before`,
  yearWetter: (mm: number) => `${mm} mm wetter`,
  yearDrier: (mm: number) => `${mm} mm drier`,
  blackIceToggle: "black ice — wet roads about to freeze",
  laundryToggle: "washing day — a morning reminder when it will dry outside",
  quietFrom: "↳ quiet from",
  quietTo: "↳ quiet until",
  whatsNewTitle: "what\u0027s new",
  whatsNewDismiss: "got it",
  shareButton: "share card",
  shareBusy: "drawing…",
  shareFailed: "could not share",
  pollenSpecies: {
    alder: "alder",
    birch: "birch",
    grass: "grass",
    mugwort: "mugwort",
    olive: "olive",
    ragweed: "ragweed",
  },
  pollenPeak: (hour: string, grains: number) => `highest around ${hour}: ${grains} grains/m³`,
  pollenHighSpan: (from: string, to: string) => `high ${from}–${to}`,
  pollenBelow: "below the high line all day",
  pollenLine: "high",
  pollenTimelineNote:
    "// the model's count per hour, Europe only; \"high\" is this app's own line per kind, not a medical scale",
  // radar
  radarTitle: "$ radar --last 2h",
  radarNoPlace: "// no place yet: pick one on the main screen, then come back",
  radarLoading: "// asking for the radar...",
  radarError: "// the radar is not reachable right now",
  radarMotionStill: "// the rain is not moving, or there is none nearby",
  radarMotion: (arrow: string, dir: string, kmh: number, eta: number | null) =>
    `${arrow} rain is moving ${dir} at about ${kmh} km/h` +
    (eta === null ? "" : `, reaching the place in about ${eta} min`),
  compassTo: [
    "north",
    "north-east",
    "east",
    "south-east",
    "south",
    "south-west",
    "west",
    "north-west",
  ],
  radarNight: "night",
  radarDay: "day",
  radarPlay: "play",
  radarPause: "pause",
  radarZoomIn: "closer",
  radarZoomOut: "wider",
  radarLegend: "light",
  radarLegendHeavy: "heavy",
  radarNote:
    "// radar: RainViewer · map: © OpenStreetMap contributors. Opening this page asks them for map tiles, so they see roughly which area you look at, nothing else",
};

type Strings = typeof EN;

const PL: Strings = {
  geoError: (msg) => `${msg}. Spróbuj [locate()] jeszcze raz albo wyszukaj miasto wyżej.`,
  locating: "szukam GPS…",
  locateBtn: "[ locate() ]",
  locatingBtn: "szukam…",
  searchPlaceholder: "szukaj miasta_",
  fetchFailed: (msg) => `nie udało się pobrać prognozy: ${msg}`,
  footer: "pogoda z open-meteo · bez ciasteczek · bez śledzenia · uwarzone z ♥ w terminalu",
  savedCities: "zapisane",
  removeCity: (name) => `usuń ${name}`,
  welcomeTitle: "Dla jakiego miejsca prognoza?",
  welcomeBody:
    "Wpisz miasto — albo pozwól aplikacji użyć lokalizacji. O zgodę zapyta tylko, jeśli to wybierzesz.",
  useMyLocation: "[ użyj mojej lokalizacji ]",
  feelsLike: (t) => `odczuwalna ${t}°`,
  online: "online",
  offline: "offline",
  servingCache: "zapisana prognoza",
  staleRefreshing: "nieaktualne, odświeżam",
  sync: "sync",
  every: (min) => `co ${min} min`,
  rainNoun: { rain: "deszcz", snow: "śnieg", thunder: "burza" },
  rainOngoing: { rain: "pada", snow: "sypie", thunder: "grzmi" },
  rainIntensity: { drizzle: "mżawka", heavy: "ulewa" },
  rainOngoingIntensity: { drizzle: "mży", heavy: "leje" },
  rainEasing: (verb, end) => `${verb}, przestanie ok. ${end}`,
  rainNoEnd: (verb) => `${verb} i nie zanosi się na koniec`,
  rainWithinHourUntil: (noun, end) => `${noun} w ciągu godziny, do ok. ${end}`,
  rainWithinHour: (noun) => `${noun} w ciągu godziny`,
  rainFromUntil: (noun, start, end) => `${noun} od ${start} do ok. ${end}`,
  rainFrom: (noun, start) => `${noun} od ${start}`,
  rainInMinutes: (min) => `deszcz za ok. ${min} min`,
  rainAnyMinute: "deszcz za chwilę",
  rainStopsInMinutes: (min) => `pada, przestanie za ok. ${min} min`,
  rainStopsAnyMinute: "pada, zaraz przestanie",
  rainRange: (noun, start, end) => `${noun} ${start}–${end}`,
  againLater: ", potem znowu",
  bandMax: (p) => `maks. ${p}%`,
  chartTitle: "Temperatura i deszcz, godzina po godzinie",
  chartDry: "bez deszczu",
  chartSummary: (lo, hi, rain) => `Od ${lo}° do ${hi}°. ${rain ?? "Deszczu nie zapowiadają."}`,
  chartHint:
    "Strzałki w lewo i w prawo przesuwają po godzinach, Home i End skaczą do pierwszej i ostatniej.",
  chartCols: {
    hour: "Godzina",
    temp: "Temperatura",
    sky: "Niebo",
    rain: "Deszcz",
    chance: "Szansa",
  },
  chartSelected: (time, temp, sky, mm, pop) =>
    `${time}, ${temp}°, ${sky}${mm ? `, ${mm}` : ""}, ${pop}% szans na deszcz`,
  chartChance: (p) => `${p}% szans`,
  chartSunrise: (at) => `wschód ${at}`,
  chartSunset: (at) => `zachód ${at}`,
  loadingForecast: "Wczytuję prognozę",
  today: "dziś",
  tomorrow: "jutro",
  dow: ["nd", "pn", "wt", "śr", "cz", "pt", "sb"],
  dayHours: "godziny",
  close: "[ zamknij ]",
  noRainThatDay: "tego dnia deszcz mało prawdopodobny",
  tFeels: "odczuwalna",
  tWind: "wiatr",
  tHumidity: "wilgotność",
  tPressure: "ciśnienie",
  tSunrise: "wschód",
  tSunset: "zachód",
  tUv: "indeks uv",
  tGusts: "porywy",
  tPrecip: "opady",
  uvBands: {
    low: "niski",
    moderate: "umiarkowany",
    high: "wysoki",
    veryHigh: "bardzo wysoki",
    extreme: "ekstremalny",
  },
  uvNotable: (uv, band) => `UV ${uv} · ${band}`,
  gustsNotable: (kmh) => `porywy do ${kmh} km/h`,
  dayUv: (uv) => `UV ${uv}`,
  dayGusts: (kmh) => `porywy ${kmh} km/h`,
  severeTitle: {
    hail: "Grad",
    storm: "Burza",
    wind: "Silny wiatr",
    heat: "Upał",
  },
  severeWind: (peak) => `porywy do ${peak} km/h`,
  severeHeat: (peak) => `do ${peak}°C`,
  severeNow: "teraz",
  severeIn: (h) => `za ok. ${h} godz.`,
  severeNote: "// wyliczone z prognozy — to nie jest oficjalne ostrzeżenie",
  refresh: "ODŚWIEŻANIE",
  refreshLabel: "co ile odświeżać (aplikacja + widget)",
  notifications: "POWIADOMIENIA",
  rainSoon: "deszcz — ostrzeżenie przed początkiem i gdy długi deszcz ma przestać",
  briefToggle: "poranny brief — jedno podsumowanie zamiast osobnych alertów",
  from: "↳ od",
  briefOn: "// brief włączony: progi poniżej decydują, o czym wspomni",
  briefOff: "// brief wyłączony: każdy próg poniżej wysyła osobny alert",
  eveningToggle: "zapowiedź jutra — wieczorem, jedna linijka",
  signalsSection: "SYGNAŁY",
  climateToggle: "na tle normy — „o 7° cieplej niż zwykle”, pierwszy przymrozek sezonu",
  smogToggle: "powietrze z najbliższej stacji państwowej (Polska)",
  smogAlertToggle: "alert smogowy — gdy stacja uzna powietrze za złe (od października do kwietnia)",
  nightSkyToggle: "nocne niebo — pełnia, nów, pogodne ciemne noce",
  activityLabel: "dobre okno dziś na",
  activityNames: ["nic", "bieganie", "rower", "suszenie prania"],
  commuteToggle: "ostrzegaj o deszczu w drodze",
  commuteHoursLabel: "↳ droga trwa",
  commuteWeekdaysToggle: "↳ tylko w dni robocze",
  commuteBackToggle: "↳ także w drodze powrotnej",
  commuteBackFrom: "↳ powrót, od",
  signalsNote:
    "// na widgecie tylko wtedy, gdy coś mówią: zły smog, duże odchylenie od normy, księżyc wart spojrzenia",
  high: "wysoka temperatura",
  low: "niska temperatura",
  swing: "duży skok z dnia na dzień",
  air: "jakość powietrza",
  uvToggle: "indeks UV — mocne słońce",
  uvThreshold: "↳ próg UV",
  gustToggle: "porywy wiatru — silny wiatr",
  gustThreshold: "↳ porywy od",
  severeToggle: "groźna pogoda — burza, grad, wichura, upał",
  pollenToggle: "pyłki — wysokie stężenie",
  pollenNote: "// wysokie pylenie trafia do porannego briefu i na widget — dane tylko dla Europy",
  uvGustNote:
    "// UV i porywy trafiają do porannego briefu; przy wyłączonym briefie każde to osobny alert",
  updateSection: "aktualizacje",
  updateToggle: "sprawdzaj nowe wersje i powiadamiaj",
  updateNote:
    "// pyta publiczną listę wydań na GitHubie, najwyżej dwa razy dziennie, także gdy aplikacja jest zamknięta; nic o Tobie ani o telefonie nie jest wysyłane",
  updateNoNotes: "// brak opisu zmian",
  updateNotifyOff: "// żeby dowiedzieć się o nowej wersji, pozwól na powiadomienia",
  updateNotifyAllow: "[ pozwól ]",
  updateNotifyRefused:
    "// Android nie pozwala aplikacji powiadamiać; zmienisz to w jego ustawieniach",
  updateNotifySettings: "[ otwórz ustawienia ]",
  updateOffer: "aplikacja może dać znać, że wyszła nowa wersja, i pokazać listę zmian",
  updateCurrent: (v: string) => `zainstalowana: ${v}`,
  updateChecked: (when: string) => `ostatnie sprawdzenie: ${when}`,
  updateUpToDate: "// masz najnowszą wersję",
  updateChecking: "sprawdzam…",
  updateAvailable: (v: string, size: string) => `// nowa wersja ${v}${size ? ` (${size})` : ""}`,
  updateCheckNow: "[ sprawdź teraz ]",
  updateInstall: "[ pobierz i zainstaluj ]",
  updateNeedsPermission:
    "// pozwól na „instalowanie nieznanych aplikacji” dla Homebrew Weather na ekranie, który się otworzył, wróć i dotknij jeszcze raz",
  updateDownloading: (pct: string) => `pobieram… ${pct}`,
  updateVerifying: "sprawdzam pobrany plik…",
  updateInstalling: "przekazuję do Androida…",
  updateConfirm: "// potwierdź aktualizację w oknie Androida",
  updateDone: "// zaktualizowano: aplikacja uruchomi się ponownie",
  updateFailed: (detail: string) => `// aktualizacja się nie udała: ${detail}`,
  updateError: (msg: string) => `// nie udało się sprawdzić: ${msg}`,
  updateOffNote: "// sprawdzanie jest wyłączone; przycisk wyżej nadal działa",
  updateBanner: (v: string) => `jest nowa wersja ${v}`,
  updateBannerLink: "[ aktualizuj ]",
  updateDismiss: "zamknij",
  statusTempToggle: "temperatura w pasku stanu",
  statusTempNote:
    "// mała liczba w pasku stanu, czcionką pikselową; zdejmij ją palcem, żeby wyłączyć",
  liveRainToggle: "odliczanie do deszczu",
  liveRainNote:
    "// „deszcz za 10 min”, odliczane od godziny przed deszczem do jego końca (Android 16+: chip w pasku stanu)",
  widgetAdd1x1: "[ dodaj 1×1 ]",
  widgetAdd4x1: "[ dodaj 4×1 ]",
  severeSettingsNote:
    "// ostrzeżenia o groźnej pogodzie zawsze przychodzą od razu, z briefem czy bez — w Polsce obejmują też oficjalne ostrzeżenia IMGW",
  threshold: "↳ próg",
  minDelta: "↳ min. różnica",
  aqiThreshold: "↳ próg AQI",
  testNotifications: "[ wyślij testowe powiadomienia ]",
  testSending: "wysyłam…",
  testSent: (n) => `// wysłano ${n} — zajrzyj do panelu powiadomień`,
  testNoPermission: "// powiadomienia są zablokowane — włącz je w ustawieniach systemu",
  testFailed: (msg) => `// nie udało się wysłać: ${msg}`,
  testWebOnly: "// powiadomienia wysyła aplikacja na Androida; to wersja w przeglądarce",
  permissionAsked: "// powiadomienia wymagają zgody — potwierdź w okienku",
  tone: "TON",
  toneHints: {
    clean: "dowcipna, ale uprzejma stopka, rzeczowe powiadomienia",
    sigma: "stopka sigma, rzeczowe powiadomienia",
    rude: "stopka sigma, celowo chamskie powiadomienia",
  },
  toneApplies: "widget, powiadomienia i ten ekran",
  footerSource: "STOPKA",
  footerSourceNames: { joke: "żart", wellbeing: "dobra rada", history: "w tym dniu" },
  footerSourceHints: {
    joke: "jedna linijka w tonie wybranym wyżej",
    wellbeing: "codzienna wskazówka dopasowana do pogody",
    history: "wydarzenie z dzisiejszej daty, pobierane z wikipedii",
  },
  footerSourceApplies: "widget i ten ekran",
  wikipedia: "wikipedia",
  widgetSection: "WIDGET NA EKRANIE GŁÓWNYM",
  widgetAdd: "[ dodaj widget ]",
  widgetAdding: "pytam launcher…",
  widgetConfirm: "// potwierdź na ekranie głównym",
  widgetNotAdded:
    "// launcher nie przyjął prośby — przytrzymaj ekran główny i dodaj widget ręcznie",
  widgetManualHint: "// przytrzymaj ekran główny → Widgety → Homebrew Weather",
  widgetPrompt: "nie masz jeszcze widgetu na ekranie głównym",
  widgetDismiss: "zamknij",
  displaySection: "EKRAN",
  contrastToggle: "wysoki kontrast",
  contrastHint: "// jaśniejszy tekst pomocniczy, mniej poświaty i linii — widget też",
  backdropToggle: "mapa miasta w tle",
  backdropHint: "// poziomice terenu — albo sylwetka miasta na płaskim — blado za temperaturą",
  language: "JĘZYK",
  languageHint: "// cała aplikacja: ten ekran, widget i powiadomienia",
  nativeNote1: "// na Androidzie ustawienia czyta bezpośrednio widget",
  nativeNote2: "// w tle — aplikacja nie musi być otwarta, żeby alerty działały.",
  aboutName: "homebrew-weather — pikselowa prognoza pogody dla programistów",
  aboutSynopsis:
    "Mała aplikacja pogodowa w stylu fosforowego terminala z lat 80.: ręcznie rysowane ikony 16×16, żart na każdą pogodę i widget, który odzywa się tylko wtedy, gdy niebo ma coś do powiedzenia.",
  aboutData1: "Pogoda i wyszukiwanie miast:",
  aboutData2:
    "— za darmo, bez klucza, bez śledzenia. Twoja lokalizacja, jeśli ją udostępnisz, trafia do Open-Meteo jako współrzędne; nazwę miejsca podaje telefon (w przeglądarce: OpenStreetMap).",
  aboutHosts:
    "Open-Meteo (pogoda, jakość powietrza, pyłki, normy klimatyczne, wyszukiwanie miast), GIOŚ (smog), IMGW (ostrzeżenia), RainViewer (radar), OpenStreetMap (kafelki mapy; Nominatim zamienia współrzędne na nazwę miejsca lub powiat, tylko w widżecie i w przeglądarce), Wikipedia („w tym dniu”), GitHub (nowe wersje). Współrzędne trafiają do usług pogody, powietrza i radaru oraz, zaokrąglone do ok. 5 km, do Nominatim; pozostałe nie dostają lokalizacji. Bez konta, reklam i analityki.",
  aboutBugs: "// TODO: nauczyć ją parzyć kawę",
  radarUsePoint: "pogoda tutaj",
  radarTapHint: "// dotknij mapy, żeby zobaczyć pogodę w dowolnym jej miejscu",
  seasonalToggle: "pory roku na żywym tle: płatki, liście",
  radarAlertToggle: "deszcz i silne opady z radaru — druga opinia obok prognozy",
  radarAlertHint:
    "// liczy, jak ruszał się deszcz przez ostatnie 20 minut; RainViewer widzi z grubsza, gdzie jesteś",
  oneThingToggle: "pasek 4×1: jedno zdanie, duże",
  oneThingHint:
    "// najprzydatniejsze zdanie dnia zamiast liczb: ostrzeżenie, deszcz, parasol, upał lub mróz",
  smogLevelLabel: "alert smogowy od poziomu",
  smogLevelNames: ["umiarkowany", "zły", "bardzo zły"],
  backupTitle: "kopia zapasowa",
  backupPlaceholder: "eksportuj i zachowaj tekst; na nowym telefonie wklej go tutaj i zaimportuj",
  backupExport: "eksport",
  backupImport: "import",
  backupCopied: "skopiowano do schowka",
  backupSelect: "zaznacz tekst i skopiuj",
  backupBad: {
    json: "to nie jest kopia zapasowa",
    format: "to nie kopia tej aplikacji",
    empty: "nie ma czego zaimportować",
  } as Record<string, string>,
  backupDone: (n: number) => `zaimportowano pozycji: ${n}`,
  backupNote: "// ustawienia i zapisane miejsca; kopii w chmurze celowo nie ma",
  diagTitle: "diagnostyka",
  diagEmpty: "brak zapisanych błędów",
  diagCopy: "kopiuj",
  diagCopied: "skopiowano",
  diagClear: "wyczyść",
  diagNote: "// tylko na tym telefonie; adresy ucięte do hosta, więc nie ma w tym miejsca",
  crtToggle: "retro ekran na widgecie",
  crtHint:
    "// linie skanowania, ciemniejsze brzegi, zaokrąglone rogi; wyłączone w wysokim kontraście",
  // widget health
  healthTitle: "kondycja widgetu",
  healthOverall: { ok: "wszystko gra", warn: "da się lepiej", bad: "nie odświeża się" },
  healthOpen: "otwórz",
  healthCheck: {
    widgets: (_s: string, v?: string): string =>
      v === "0" ? "nie ma jeszcze widgetu" : `widgetów na ekranie: ${v}`,
    fresh: (s: string, v?: string): string =>
      s === "ok"
        ? `odświeżony ${v} temu`
        : s === "warn"
          ? `ostatnie odświeżenie ${v} temu, powinno być co 30 minut`
          : v
            ? `ostatnie odświeżenie ${v} temu, widget utknął`
            : "nigdy się nie odświeżył",
    battery: (s: string): string =>
      s === "ok"
        ? "bateria: bez ograniczeń"
        : "bateria: Android może wstrzymywać odświeżanie, ustaw aplikację na „bez ograniczeń”",
    notifications: (s: string): string =>
      s === "ok" ? "powiadomienia włączone" : "powiadomienia wyłączone, alerty nie dojdą",
    unused: (): string =>
      "Android wstrzymuje aplikacje nieotwierane od tygodni: wyłącz „wstrzymaj działanie aplikacji, jeśli nie jest używana”",
    autostart: (): string =>
      "producent telefonu ma własny przełącznik: zezwól tej aplikacji na autostart",
  },
  // pollen timeline
  pollenTitle: "pyłki dzisiaj",
  accuracyTitle: "jak sprawdziła się prognoza",
  accuracySummary: (hits: number, days: number, err: number) =>
    `maksimum w granicach 2° przez ${hits} z ${days} dni, średnio o ${err.toFixed(1)}° obok`,
  accuracyMin: (err: number) => `minimum: średnio o ${err.toFixed(1)}° obok`,
  accuracyRain: (right: number, days: number) =>
    `deszcz albo bez deszczu: trafiona ${right} z ${days} dni`,
  accuracyRainDay: "zapowiedź deszczu: trafiona (✓) albo nie (✗)",
  weekendTitle: "weekend",
  weekendNoWindow: "brak dobrego okna",
  weekendActivity: { run: "bieganie", bike: "rower", laundry: "pranie" },
  soundToggle: "dźwięki terminala (ciche kliknięcia i sygnał alertu)",
  appThemeLabel: "kolor aplikacji",
  appThemeNames: { green: "zielony", amber: "bursztyn", cyan: "cyjan", crimson: "karmazyn" },
  calendarButton: "dodaj deszcz do kalendarza",
  frostAlertToggle: "mróz jutro rano — ostrzeżenie dzień wcześniej",
  heatTomorrowToggle: "upał jutro — ostrzeżenie dzień wcześniej (według Twojego progu upału)",
  windTomorrowToggle:
    "silny wiatr jutro — ostrzeżenie dzień wcześniej (według Twojego progu porywów)",
  changelogTitle: "historia wersji",
  changelogMore: "pokaż wszystkie wersje",
  changelogLess: "pokaż mniej",
  stormTomorrowToggle: "burza jutro — ostrzeżenie dzień wcześniej",
  quietToggle:
    "ciche godziny — alerty dnia czekają do rana (deszcz, burze i ostrzeżenia dalej dzwonią)",
  fogToggle: "mgła — ostrzeżenie w mglisty poranek",
  pollenAllergensLabel: "alert o pyłkach każdego ranka dla: (nic nie wybrano, nic nie przyjdzie)",
  yearTitle: "rok w pogodzie",
  yearShow: "pokaż ostatnie 12 miesięcy",
  yearLoading: "czytam archiwum…",
  yearError: "nie udało się odczytać archiwum",
  yearNote: "// pyta archiwum Open-Meteo o to miejsce, tylko po naciśnięciu przycisku",
  yearCardTitle: "MÓJ ROK",
  yearHottest: "najgorętszy dzień",
  yearColdest: "najzimniejszy dzień",
  yearWettest: "najbardziej deszczowy dzień",
  yearFrostDays: "dni z mrozem",
  yearHotDays: "upalne dni (30°+)",
  yearRainyDays: "dni z deszczem",
  yearTotalRain: "deszczu w sumie",
  yearFooter: (days: number) => `ostatnie ${days} dni`,
  yearWarmer: (d: string) => `o ${d}° cieplej niż rok wcześniej`,
  yearColder: (d: string) => `o ${d}° chłodniej niż rok wcześniej`,
  yearWetter: (mm: number) => `o ${mm} mm więcej deszczu`,
  yearDrier: (mm: number) => `o ${mm} mm mniej deszczu`,
  blackIceToggle: "gołoledź — mokre drogi, które zamarzną",
  laundryToggle: "dzień na pranie — poranne przypomnienie, gdy wyschnie na dworze",
  quietFrom: "↳ cisza od",
  quietTo: "↳ cisza do",
  whatsNewTitle: "co nowego",
  whatsNewDismiss: "jasne",
  shareButton: "udostępnij kartę",
  shareBusy: "rysuję…",
  shareFailed: "nie udało się udostępnić",
  pollenSpecies: {
    alder: "olsza",
    birch: "brzoza",
    grass: "trawy",
    mugwort: "bylica",
    olive: "oliwka",
    ragweed: "ambrozja",
  },
  pollenPeak: (hour: string, grains: number) => `najwięcej około ${hour}: ${grains} ziaren/m³`,
  pollenHighSpan: (from: string, to: string) => `wysokie ${from}–${to}`,
  pollenBelow: "przez cały dzień poniżej progu",
  pollenLine: "wysokie",
  pollenTimelineNote:
    "// liczba z modelu na każdą godzinę, tylko Europa; „wysokie” to próg tej aplikacji dla danego gatunku, nie skala medyczna",
  // radar
  radarTitle: "$ radar --last 2h",
  radarNoPlace: "// jeszcze nie ma miejsca: wybierz je na ekranie głównym i wróć",
  radarLoading: "// pytam o radar...",
  radarError: "// radar jest teraz nieosiągalny",
  radarMotionStill: "// opady stoją w miejscu albo ich nie ma w pobliżu",
  radarMotion: (arrow: string, dir: string, kmh: number, eta: number | null) =>
    `${arrow} opady przesuwają się na ${dir}, ok. ${kmh} km/h` +
    (eta === null ? "" : `, dotrą do miejsca za ok. ${eta} min`),
  compassTo: [
    "północ",
    "północny wschód",
    "wschód",
    "południowy wschód",
    "południe",
    "południowy zachód",
    "zachód",
    "północny zachód",
  ],
  radarNight: "noc",
  radarDay: "dzień",
  radarPlay: "odtwórz",
  radarPause: "pauza",
  radarZoomIn: "bliżej",
  radarZoomOut: "szerzej",
  radarLegend: "słabo",
  radarLegendHeavy: "silnie",
  radarNote:
    "// radar: RainViewer · mapa: © współtwórcy OpenStreetMap. Otwarcie tej strony pobiera od nich kafelki mapy, więc widzą z grubsza, na jaki obszar patrzysz, i nic poza tym",
};

export const STRINGS: Record<Lang, Strings> = { en: EN, pl: PL };
export type { Strings };

type I18n = { lang: Lang; t: Strings; setLang: (l: Lang) => void };

const I18nContext = createContext<I18n>({ lang: "en", t: EN, setLang: () => {} });

export function I18nProvider({ children }: { children: ReactNode }) {
  const [lang, setLangState] = useState<Lang>("en");
  useEffect(() => {
    loadLang().then(setLangState);
  }, []);
  useEffect(() => {
    if (typeof document !== "undefined") document.documentElement.lang = lang;
  }, [lang]);
  const setLang = (l: Lang) => {
    setLangState(l);
    void saveLang(l);
  };
  return createElement(
    I18nContext.Provider,
    { value: { lang, t: STRINGS[lang], setLang } },
    children,
  );
}

export function useI18n(): I18n {
  return useContext(I18nContext);
}
