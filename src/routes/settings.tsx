import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import {
  loadRefreshInterval,
  saveRefreshInterval,
  loadNotificationSettings,
  saveNotificationSettings,
  loadTone,
  saveTone,
  loadFooterSource,
  saveFooterSource,
  loadHighContrastChoice,
  saveHighContrast,
  loadAppBackdrop,
  loadCrt,
  loadStripOneThing,
  loadSeasonalScene,
  saveSeasonalScene,
  saveStripOneThing,
  saveCrt,
  saveAppBackdrop,
  DEFAULT_APP_BACKDROP,
  DEFAULT_NOTIFICATION_SETTINGS,
  DEFAULT_TONE,
  DEFAULT_FOOTER_SOURCE,
  type RefreshInterval,
  type NotificationSettings,
  type Tone,
  type FooterSource,
} from "@/lib/settings";
import { applyContrast, resolveContrast } from "@/lib/contrast";
import { AddWidgetButton } from "@/components/AddWidget";
import { loadSound, saveSound } from "@/lib/sound";
import { APP_THEMES, loadAppTheme, saveAppTheme, type AppTheme } from "@/lib/app-theme";
import { Toggle } from "@/components/Toggle";
import { DiagLogPanel } from "@/components/DiagLogPanel";
import { WidgetHealth } from "@/components/WidgetHealth";
import { BackupPanel } from "@/components/BackupPanel";
import { UpdatePanel } from "@/components/UpdatePanel";
import { StudioBadge } from "@/components/StudioBadge";
import { useWidgetStatus } from "@/hooks/useWidgetStatus";
import { useI18n, type Lang } from "@/lib/i18n";
import {
  ensureNotificationPermission,
  isNative,
  refreshWidgets,
  applyLiveNotifications,
  sendTestNotifications,
} from "@/lib/native";

const TONES: Tone[] = ["clean", "sigma", "rude"];
const FOOTER_SOURCES: FooterSource[] = ["joke", "wellbeing", "history"];
const LANGS: Array<{ id: Lang; label: string }> = [
  { id: "pl", label: "polski" },
  { id: "en", label: "english" },
];

/** Settings keys that turn a notification on — enabling one asks for permission. */
const NOTIFYING: Array<keyof NotificationSettings> = [
  "rainEnabled",
  "briefEnabled",
  "eveningEnabled",
  "highEnabled",
  "lowEnabled",
  "swingEnabled",
  "aqiEnabled",
  "uvEnabled",
  "gustEnabled",
  "severeEnabled",
  "statusBarTempEnabled",
  "liveRainEnabled",
  "commuteEnabled",
  "commuteBackEnabled",
  "smogAlertEnabled",
  "frostAlertEnabled",
  "heatTomorrowEnabled",
  "windTomorrowEnabled",
  "stormTomorrowEnabled",
  "blackIceEnabled",
  "fogAlertEnabled",
  "laundryReminderEnabled",
  "quietEnabled",
  "radarAlertEnabled",
];

export const Route = createFileRoute("/settings")({
  head: () => ({
    meta: [
      { title: "settings — Homebrew Weather" },
      {
        name: "description",
        content: "Configure refresh interval, notifications, tone and language.",
      },
    ],
  }),
  component: Settings,
});

function ThresholdInput({
  label,
  value,
  onChange,
  suffix = "°C",
  disabled,
  min,
  max,
}: {
  label: string;
  value: number;
  onChange: (v: number) => void;
  suffix?: string;
  disabled?: boolean;
  min?: number;
  max?: number;
}) {
  return (
    <label className="flex items-center justify-between gap-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-sm">
      <span className={disabled ? "text-[color:var(--phosphor-dim)]" : ""}>{label}</span>
      <span className="flex items-center gap-1">
        <input
          type="number"
          value={value}
          min={min}
          max={max}
          disabled={disabled}
          onChange={(e) => onChange(Number(e.target.value))}
          // Typing "45" passes through "4"; only a finished entry is held to the range.
          onBlur={() => {
            if (min == null || max == null) return;
            const v = Number.isFinite(value) ? Math.min(max, Math.max(min, value)) : min;
            if (v !== value) onChange(v);
          }}
          className="w-16 bg-transparent text-right outline-none disabled:opacity-40"
        />
        <span className="text-[color:var(--phosphor-dim)]">{suffix}</span>
      </span>
    </label>
  );
}

function HourSelect({
  label,
  value,
  hours,
  disabled,
  onChange,
}: {
  label: string;
  value: number;
  hours: number[];
  disabled: boolean;
  onChange: (h: number) => void;
}) {
  return (
    <label className="flex items-center justify-between gap-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-sm">
      <span className={disabled ? "text-[color:var(--phosphor-dim)]" : ""}>{label}</span>
      <select
        value={value}
        disabled={disabled}
        onChange={(e) => onChange(Number(e.target.value))}
        className="bg-transparent border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[color:var(--phosphor)] focus:outline-none focus:border-[color:var(--phosphor)] disabled:opacity-40"
      >
        {hours.map((h) => (
          <option key={h} value={h}>
            {String(h).padStart(2, "0")}:00
          </option>
        ))}
      </select>
    </label>
  );
}

function Settings() {
  const { lang, t, setLang } = useI18n();
  const [interval, setInterval] = useState<RefreshInterval>(30);
  const [notif, setNotif] = useState<NotificationSettings>(DEFAULT_NOTIFICATION_SETTINGS);
  const [tone, setTone] = useState<Tone>(DEFAULT_TONE);
  const [footerSource, setFooterSource] = useState<FooterSource>(DEFAULT_FOOTER_SOURCE);
  // null = never chosen: the system's "more contrast" setting decides.
  const [contrastChoice, setContrastChoice] = useState<boolean | null>(null);
  const [backdrop, setBackdrop] = useState(DEFAULT_APP_BACKDROP);
  const [crt, setCrt] = useState(false);
  const [oneThing, setOneThing] = useState(false);
  const [seasonal, setSeasonal] = useState(true);
  const [sound, setSound] = useState(false);
  const [appTheme, setAppTheme] = useState<AppTheme>("green");
  const { status: widget } = useWidgetStatus();
  const [loaded, setLoaded] = useState(false);
  const [testState, setTestState] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([
      loadRefreshInterval(),
      loadNotificationSettings(),
      loadTone(),
      loadFooterSource(),
      loadHighContrastChoice(),
      loadAppBackdrop(),
      loadCrt(),
      loadStripOneThing(),
      loadSeasonalScene(),
    ]).then(([i, n, t, f, c, b, crtOn, one, season]) => {
      setInterval(i);
      setNotif(n);
      setTone(t);
      setFooterSource(f);
      setContrastChoice(c);
      setBackdrop(b);
      setCrt(crtOn);
      setOneThing(one);
      setSeasonal(season);
      setLoaded(true);
    });
  }, []);

  // Language and tone show on the home screen too, so widgets are re-rendered
  // as soon as either changes rather than at their next scheduled refresh.
  const firstRender = useRef(true);
  useEffect(() => {
    if (!loaded) return;
    saveTone(tone).then(() => {
      if (firstRender.current) firstRender.current = false;
      else refreshWidgets();
    });
  }, [tone, loaded]);

  // The widget's footer and colours follow these two as well, so it is
  // re-rendered once the new value is stored.
  const changeFooterSource = (id: FooterSource) => {
    setFooterSource(id);
    void saveFooterSource(id).then(refreshWidgets);
  };

  const contrastOn = resolveContrast(contrastChoice) === "high";
  const changeContrast = (on: boolean) => {
    setContrastChoice(on);
    applyContrast(on);
    void saveHighContrast(on).then(refreshWidgets);
  };

  const changeSeasonal = (on: boolean) => {
    setSeasonal(on);
    void saveSeasonalScene(on).then(refreshWidgets);
  };

  const changeOneThing = (on: boolean) => {
    setOneThing(on);
    void saveStripOneThing(on).then(refreshWidgets);
  };

  useEffect(() => {
    void loadSound().then(setSound);
    void loadAppTheme().then(setAppTheme);
  }, []);

  const changeSound = (on: boolean) => {
    setSound(on);
    void saveSound(on);
  };

  const changeTheme = (theme: AppTheme) => {
    setAppTheme(theme);
    void saveAppTheme(theme);
  };

  const changeCrt = (on: boolean) => {
    setCrt(on);
    void saveCrt(on).then(refreshWidgets);
  };

  const changeBackdrop = (on: boolean) => {
    setBackdrop(on);
    void saveAppBackdrop(on);
  };

  const changeLang = (l: Lang) => {
    setLang(l);
    // setLang saves asynchronously; give it a moment before widgets re-read it.
    window.setTimeout(refreshWidgets, 300);
  };

  useEffect(() => {
    if (loaded) saveRefreshInterval(interval);
  }, [interval, loaded]);

  useEffect(() => {
    if (loaded) saveNotificationSettings(notif);
  }, [notif, loaded]);

  // The status bar temperature and the rain countdown act at once: once the new value is stored,
  // the native side posts or removes the notification (and keeps the refresh running).
  const firstLive = useRef(true);
  useEffect(() => {
    if (!loaded) return;
    if (firstLive.current) {
      firstLive.current = false;
      return;
    }
    void saveNotificationSettings(notif).then(applyLiveNotifications);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [notif.statusBarTempEnabled, notif.liveRainEnabled]);

  const patch = (p: Partial<NotificationSettings>) => {
    setNotif((prev) => ({ ...prev, ...p }));
    // Turning a notification on is the moment permission is obviously needed —
    // previously it was only ever asked for when adding a widget.
    const enabling = NOTIFYING.some((k) => p[k] === true);
    if (enabling && isNative()) {
      void ensureNotificationPermission().then((granted) => {
        if (!granted) setTestState(t.testNoPermission);
      });
    }
  };

  const sendTest = async () => {
    if (!isNative()) {
      setTestState(t.testWebOnly);
      return;
    }
    setTestState(t.testSending);
    const granted = await ensureNotificationPermission();
    if (!granted) {
      setTestState(t.testNoPermission);
      return;
    }
    try {
      const r = await sendTestNotifications();
      setTestState(r.granted ? t.testSent(r.sent) : t.testNoPermission);
    } catch (e) {
      setTestState(t.testFailed((e as Error).message));
    }
  };

  return (
    <div className="mx-auto max-w-2xl px-4 py-8 sm:px-6">
      <Link
        to="/"
        className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)] hover:text-[color:var(--phosphor)]"
      >
        ← cd ~/
      </Link>
      <h1 className="mt-4 font-display text-4xl crt-glow">$ vim /etc/homebrew-weather.conf</h1>

      <div className="terminal-box mt-6 space-y-4 p-5 text-sm">
        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.language}
          </div>
          <div className="grid grid-cols-2 gap-2">
            {LANGS.map((l) => (
              <button
                key={l.id}
                type="button"
                onClick={() => changeLang(l.id)}
                className={
                  "border px-3 py-2 text-sm uppercase tracking-widest " +
                  (lang === l.id
                    ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                    : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                }
              >
                {l.label}
              </button>
            ))}
          </div>
          <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
            {t.languageHint}
          </p>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.refresh}
          </div>
          <label className="flex items-center justify-between gap-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-2">
            <span>{t.refreshLabel}</span>
            <select
              value={interval}
              onChange={(e) => setInterval(Number(e.target.value) as RefreshInterval)}
              className="bg-transparent border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[color:var(--phosphor)] focus:outline-none focus:border-[color:var(--phosphor)]"
            >
              <option value={15}>15m</option>
              <option value={30}>30m</option>
              <option value={60}>1h</option>
              <option value={180}>3h</option>
              <option value={360}>6h</option>
            </select>
          </label>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.notifications}
          </div>
          <div className="space-y-2">
            <Toggle
              label={t.rainSoon}
              checked={notif.rainEnabled}
              onChange={(v) => patch({ rainEnabled: v })}
            />
            <Toggle
              label={t.briefToggle}
              checked={notif.briefEnabled}
              onChange={(v) => patch({ briefEnabled: v })}
            />
            <HourSelect
              label={t.from}
              value={notif.briefHour}
              hours={[5, 6, 7, 8, 9, 10, 11]}
              disabled={!notif.briefEnabled}
              onChange={(h) => patch({ briefHour: h })}
            />
            <Toggle
              label={t.eveningToggle}
              checked={notif.eveningEnabled}
              onChange={(v) => patch({ eveningEnabled: v })}
            />
            <HourSelect
              label={t.from}
              value={notif.eveningHour}
              hours={[17, 18, 19, 20, 21, 22]}
              disabled={!notif.eveningEnabled}
              onChange={(h) => patch({ eveningHour: h })}
            />
            <p className="px-1 pt-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {notif.briefEnabled ? t.briefOn : t.briefOff}
            </p>
            <Toggle
              label={t.high}
              checked={notif.highEnabled}
              onChange={(v) => patch({ highEnabled: v })}
            />
            <ThresholdInput
              label={t.threshold}
              value={notif.highThreshold}
              disabled={!notif.highEnabled}
              onChange={(v) => patch({ highThreshold: v })}
            />
            <Toggle
              label={t.low}
              checked={notif.lowEnabled}
              onChange={(v) => patch({ lowEnabled: v })}
            />
            <ThresholdInput
              label={t.threshold}
              value={notif.lowThreshold}
              disabled={!notif.lowEnabled}
              onChange={(v) => patch({ lowThreshold: v })}
            />
            <Toggle
              label={t.swing}
              checked={notif.swingEnabled}
              onChange={(v) => patch({ swingEnabled: v })}
            />
            <ThresholdInput
              label={t.minDelta}
              value={notif.swingThreshold}
              disabled={!notif.swingEnabled}
              onChange={(v) => patch({ swingThreshold: v })}
            />
            <Toggle
              label={t.air}
              checked={notif.aqiEnabled}
              onChange={(v) => patch({ aqiEnabled: v })}
            />
            <ThresholdInput
              label={t.aqiThreshold}
              value={notif.aqiThreshold}
              disabled={!notif.aqiEnabled}
              onChange={(v) => patch({ aqiThreshold: v })}
              suffix="AQI"
            />
            <Toggle
              label={t.uvToggle}
              checked={notif.uvEnabled}
              onChange={(v) => patch({ uvEnabled: v })}
            />
            <ThresholdInput
              label={t.uvThreshold}
              value={notif.uvThreshold}
              disabled={!notif.uvEnabled}
              onChange={(v) => patch({ uvThreshold: v })}
              suffix="UV"
              min={3}
              max={11}
            />
            <Toggle
              label={t.gustToggle}
              checked={notif.gustEnabled}
              onChange={(v) => patch({ gustEnabled: v })}
            />
            <ThresholdInput
              label={t.gustThreshold}
              value={notif.gustThreshold}
              disabled={!notif.gustEnabled}
              onChange={(v) => patch({ gustThreshold: v })}
              suffix="km/h"
              min={30}
              max={120}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.uvGustNote}
            </p>
            <Toggle
              label={t.pollenToggle}
              checked={notif.pollenEnabled}
              onChange={(v) => patch({ pollenEnabled: v })}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.pollenNote}
            </p>
            <Toggle
              label={t.severeToggle}
              checked={notif.severeEnabled}
              onChange={(v) => patch({ severeEnabled: v })}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.severeSettingsNote}
            </p>
            <Toggle
              label={t.statusTempToggle}
              checked={notif.statusBarTempEnabled}
              onChange={(v) => patch({ statusBarTempEnabled: v })}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.statusTempNote}
            </p>
            <Toggle
              label={t.liveRainToggle}
              checked={notif.liveRainEnabled}
              onChange={(v) => patch({ liveRainEnabled: v })}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.liveRainNote}
            </p>
            <button
              type="button"
              onClick={() => void sendTest()}
              className="mt-1 w-full border border-[color:var(--phosphor)] px-3 py-2 text-xs uppercase tracking-widest hover:bg-[color:var(--phosphor)] hover:text-black"
            >
              {t.testNotifications}
            </button>
            {testState && (
              <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--amber)]">
                {testState}
              </p>
            )}
          </div>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.tone}
          </div>
          <div className="grid grid-cols-3 gap-2">
            {TONES.map((id) => (
              <button
                key={id}
                type="button"
                onClick={() => setTone(id)}
                className={
                  "border px-3 py-2 text-sm uppercase tracking-widest " +
                  (tone === id
                    ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                    : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                }
              >
                {id}
              </button>
            ))}
          </div>
          <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
            {"// "}
            {t.toneHints[tone]} · {t.toneApplies}
          </p>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.signalsSection}
          </div>
          <div className="space-y-2">
            <Toggle
              label={t.climateToggle}
              checked={notif.climateEnabled}
              onChange={(v) => patch({ climateEnabled: v })}
            />
            <Toggle
              label={t.smogToggle}
              checked={notif.smogEnabled}
              onChange={(v) => patch({ smogEnabled: v })}
            />
            <Toggle
              label={t.frostAlertToggle}
              checked={notif.frostAlertEnabled}
              onChange={(v) => patch({ frostAlertEnabled: v })}
            />
            <Toggle
              label={t.heatTomorrowToggle}
              checked={notif.heatTomorrowEnabled}
              onChange={(v) => patch({ heatTomorrowEnabled: v })}
            />
            <Toggle
              label={t.windTomorrowToggle}
              checked={notif.windTomorrowEnabled}
              onChange={(v) => patch({ windTomorrowEnabled: v })}
            />
            <Toggle
              label={t.stormTomorrowToggle}
              checked={notif.stormTomorrowEnabled}
              onChange={(v) => patch({ stormTomorrowEnabled: v })}
            />
            <Toggle
              label={t.blackIceToggle}
              checked={notif.blackIceEnabled}
              onChange={(v) => patch({ blackIceEnabled: v })}
            />
            <Toggle
              label={t.fogToggle}
              checked={notif.fogAlertEnabled}
              onChange={(v) => patch({ fogAlertEnabled: v })}
            />
            <div className="px-1 pt-1 text-sm text-[color:var(--phosphor-dim)]">
              {t.pollenAllergensLabel}
            </div>
            <div className="grid grid-cols-3 gap-2 sm:grid-cols-6">
              {Object.values(t.pollenSpecies).map((name, bit) => {
                const on = (notif.pollenAllergens & (1 << bit)) !== 0;
                return (
                  <button
                    key={name}
                    type="button"
                    onClick={() => patch({ pollenAllergens: notif.pollenAllergens ^ (1 << bit) })}
                    aria-pressed={on}
                    className={
                      "border px-2 py-2 text-xs uppercase tracking-widest " +
                      (on
                        ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                        : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                    }
                  >
                    {name}
                  </button>
                );
              })}
            </div>
            <Toggle
              label={t.laundryToggle}
              checked={notif.laundryReminderEnabled}
              onChange={(v) => patch({ laundryReminderEnabled: v })}
            />
            <Toggle
              label={t.quietToggle}
              checked={notif.quietEnabled}
              onChange={(v) => patch({ quietEnabled: v })}
            />
            <HourSelect
              label={t.quietFrom}
              value={notif.quietFrom}
              hours={[19, 20, 21, 22, 23, 0]}
              disabled={!notif.quietEnabled}
              onChange={(h) => patch({ quietFrom: h })}
            />
            <HourSelect
              label={t.quietTo}
              value={notif.quietTo}
              hours={[5, 6, 7, 8, 9, 10]}
              disabled={!notif.quietEnabled}
              onChange={(h) => patch({ quietTo: h })}
            />
            <Toggle
              label={t.radarAlertToggle}
              checked={notif.radarAlertEnabled}
              onChange={(v) => patch({ radarAlertEnabled: v })}
            />
            <p className="px-1 pb-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.radarAlertHint}
            </p>
            <Toggle
              label={t.smogAlertToggle}
              checked={notif.smogAlertEnabled}
              onChange={(v) => patch({ smogAlertEnabled: v })}
            />
            <div className="text-[color:var(--phosphor-dim)] px-1 pt-1 text-sm">
              {t.smogLevelLabel}
            </div>
            <div className="grid grid-cols-3 gap-2">
              {t.smogLevelNames.map((name, i) => (
                <button
                  key={name}
                  type="button"
                  disabled={!notif.smogAlertEnabled}
                  onClick={() => patch({ smogAlertLevel: i + 3 })}
                  aria-pressed={notif.smogAlertLevel === i + 3}
                  className={
                    "border px-2 py-2 text-xs uppercase tracking-widest disabled:opacity-40 " +
                    (notif.smogAlertLevel === i + 3
                      ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                      : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                  }
                >
                  {name}
                </button>
              ))}
            </div>
            <Toggle
              label={t.nightSkyToggle}
              checked={notif.nightSkyEnabled}
              onChange={(v) => patch({ nightSkyEnabled: v })}
            />
            <div className="text-[color:var(--phosphor-dim)] px-1 pt-1 text-sm">
              {t.activityLabel}
            </div>
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              {t.activityNames.map((name, id) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => patch({ activity: id })}
                  aria-pressed={notif.activity === id}
                  className={
                    "border px-2 py-2 text-xs uppercase tracking-widest " +
                    (notif.activity === id
                      ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                      : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                  }
                >
                  {name}
                </button>
              ))}
            </div>
            <Toggle
              label={t.commuteToggle}
              checked={notif.commuteEnabled}
              onChange={(v) => patch({ commuteEnabled: v })}
            />
            <HourSelect
              label={t.from}
              value={notif.commuteHour}
              hours={[5, 6, 7, 8, 9, 10, 14, 15, 16, 17, 18]}
              disabled={!notif.commuteEnabled}
              onChange={(h) => patch({ commuteHour: h })}
            />
            <ThresholdInput
              label={t.commuteHoursLabel}
              value={notif.commuteHours}
              disabled={!notif.commuteEnabled}
              onChange={(v) => patch({ commuteHours: v })}
              suffix="h"
              min={1}
              max={6}
            />
            <Toggle
              label={t.commuteWeekdaysToggle}
              checked={notif.commuteWeekdays}
              onChange={(v) => patch({ commuteWeekdays: v })}
            />
            <Toggle
              label={t.commuteBackToggle}
              checked={notif.commuteBackEnabled}
              onChange={(v) => patch({ commuteBackEnabled: v })}
            />
            <HourSelect
              label={t.commuteBackFrom}
              value={notif.commuteBackHour}
              hours={[11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21]}
              disabled={!notif.commuteEnabled || !notif.commuteBackEnabled}
              onChange={(h) => patch({ commuteBackHour: h })}
            />
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.signalsNote}
            </p>
          </div>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.footerSource}
          </div>
          <div className="grid grid-cols-3 gap-2">
            {FOOTER_SOURCES.map((id) => (
              <button
                key={id}
                type="button"
                onClick={() => changeFooterSource(id)}
                aria-pressed={footerSource === id}
                className={
                  "border px-2 py-2 text-xs uppercase tracking-widest sm:text-sm " +
                  (footerSource === id
                    ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                    : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                }
              >
                {t.footerSourceNames[id]}
              </button>
            ))}
          </div>
          <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
            {"// "}
            {t.footerSourceHints[footerSource]} · {t.footerSourceApplies}
          </p>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.displaySection}
          </div>
          <Toggle label={t.contrastToggle} checked={contrastOn} onChange={changeContrast} />
          <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
            {t.contrastHint}
          </p>
          <div className="mt-3">
            <Toggle label={t.seasonalToggle} checked={seasonal} onChange={changeSeasonal} />
            <Toggle label={t.oneThingToggle} checked={oneThing} onChange={changeOneThing} />
            <p className="px-1 pt-2 pb-3 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.oneThingHint}
            </p>
            <Toggle label={t.crtToggle} checked={crt} onChange={changeCrt} />
            <Toggle label={t.soundToggle} checked={sound} onChange={changeSound} />
            <div className="px-1 pt-1 text-sm text-[color:var(--phosphor-dim)]">
              {t.appThemeLabel}
            </div>
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              {APP_THEMES.map((id) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => changeTheme(id)}
                  aria-pressed={appTheme === id}
                  className={
                    "border px-2 py-2 text-xs uppercase tracking-widest " +
                    (appTheme === id
                      ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                      : "border-[color:var(--phosphor-dim)]/40 hover:border-[color:var(--phosphor)]")
                  }
                >
                  {t.appThemeNames[id]}
                </button>
              ))}
            </div>
            <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.crtHint}
            </p>
          </div>
          <div className="mt-3">
            <Toggle label={t.backdropToggle} checked={backdrop} onChange={changeBackdrop} />
            <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.backdropHint}
            </p>
          </div>
        </div>

        <div>
          <div className="mb-2 text-[color:var(--phosphor-dim)] uppercase tracking-widest">
            {t.widgetSection}
          </div>
          {widget?.pinSupported ? (
            <span className="flex flex-wrap items-center gap-2">
              <AddWidgetButton />
              <AddWidgetButton kind="temp" label={t.widgetAdd1x1} />
              <AddWidgetButton kind="strip" label={t.widgetAdd4x1} />
            </span>
          ) : (
            <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
              {t.widgetManualHint}
            </p>
          )}
        </div>

        <WidgetHealth />

        <DiagLogPanel />

        <BackupPanel />

        <UpdatePanel />

        <p className="text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
          {t.nativeNote1}
          <br />
          {t.nativeNote2}
        </p>

        <StudioBadge />
      </div>
    </div>
  );
}
