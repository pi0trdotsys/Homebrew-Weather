import type { HealthFacts } from "./widget-health";
import { Capacitor, registerPlugin, type PluginListenerHandle } from "@capacitor/core";

// The native half of the app (android/.../HbwPlugin.kt), reachable only inside
// the Android app. In a browser every call here is a no-op that says so —
// callers check `isNative()` or handle `null` rather than catching errors.

type HbwPlugin = {
  reverseGeocode(opts: { lat: number; lon: number }): Promise<{ name: string | null }>;
  notificationStatus(): Promise<{ granted: boolean }>;
  requestNotifications(): Promise<{ granted: boolean }>;
  sendTestNotifications(): Promise<{ granted: boolean; sent: number }>;
  refreshWidgets(): Promise<{ count: number }>;
  widgetStatus(): Promise<{ pinSupported: boolean; count: number }>;
  requestPinWidget(opts?: { kind?: PinKind }): Promise<{ requested: boolean }>;
  widgetHealth(): Promise<HealthFacts>;
  diagLog(): Promise<{ text: string }>;
  clearDiagLog(): Promise<void>;
  openSystemSettings(opts: { target: "battery" | "app" }): Promise<{ opened: boolean }>;
  shareImage(opts: { png: string }): Promise<{ shared: boolean }>;
  addCalendarEvent(opts: {
    title: string;
    start: number;
    end: number;
    notes: string;
  }): Promise<{ opened: boolean }>;
  applyLiveNotifications(): Promise<{ granted: boolean }>;
  checkForUpdate(opts?: { force?: boolean }): Promise<UpdateInfo>;
  installUpdate(): Promise<{ state: "started" | "needs-permission" | "none" }>;
  takeUpdateRequest(): Promise<UpdateRequest>;
  updateSeen(): Promise<void>;
  addListener(event: string, handler: (data: never) => void): Promise<PluginListenerHandle>;
};

/** What the native side knows about updates: see HbwPlugin.checkForUpdate. */
export type UpdateInfo = {
  state: "disabled" | "current" | "available" | "error";
  current: string | null;
  /** Whether Android lets this app start an install (the "install unknown apps" switch). */
  canInstall: boolean;
  /** Epoch ms of the last successful check; 0 if never. */
  lastCheckedAt: number;
  latest?: string;
  tag?: string;
  /** What every version since the installed one changed, newest first. */
  changes?: { version: string; notes: string }[];
  sizeBytes?: number;
  pageUrl?: string;
  message?: string;
};

/** What the user asked for by touching the "new version" notification: see HbwPlugin.takeUpdateRequest. */
export type UpdateRequest = { open: boolean; install: boolean };

/** Which widget to pin: the main one, the 1x1 temperature or the 4x1 strip. */
export type PinKind = "main" | "temp" | "strip";

const Hbw = registerPlugin<HbwPlugin>("Hbw");

export const isNative = () => Capacitor.isNativePlatform();

/** Place name from the device's own geocoder, or null (browser, no match). */
export async function nativePlaceName(lat: number, lon: number): Promise<string | null> {
  if (!isNative()) return null;
  try {
    return (await Hbw.reverseGeocode({ lat, lon })).name ?? null;
  } catch {
    return null;
  }
}

/** Asks for notification permission if it isn't granted yet; true if granted. */
export async function ensureNotificationPermission(): Promise<boolean> {
  if (!isNative()) return false;
  try {
    const status = await Hbw.notificationStatus();
    if (status.granted) return true;
    return (await Hbw.requestNotifications()).granted;
  } catch {
    return false;
  }
}

export async function sendTestNotifications(): Promise<{ granted: boolean; sent: number }> {
  return Hbw.sendTestNotifications();
}

/** Re-render home-screen widgets now, e.g. after a language or tone change. */
export function refreshWidgets(): void {
  if (!isNative()) return;
  Hbw.refreshWidgets().catch(() => {});
}

export type WidgetStatus = { pinSupported: boolean; count: number };

/**
 * Whether the launcher lets the app pin a widget, and how many are placed.
 * Never throws: in a browser — or an older build of the app that lacks the
 * method — it answers "not supported, none".
 */
export async function widgetStatus(): Promise<WidgetStatus> {
  if (!isNative()) return { pinSupported: false, count: 0 };
  try {
    const s = await Hbw.widgetStatus();
    return { pinSupported: s.pinSupported === true, count: Number(s.count) || 0 };
  } catch {
    return { pinSupported: false, count: 0 };
  }
}

/** The facts for the widget-health panel, or null outside the app (or in a build that lacks the method). Never throws. */
export async function widgetHealth(): Promise<HealthFacts | null> {
  if (!isNative()) return null;
  try {
    const h = await Hbw.widgetHealth();
    return {
      count: Number(h.count) || 0,
      lastUpdateAt: Number(h.lastUpdateAt) || 0,
      notificationsGranted: h.notificationsGranted === true,
      batteryUnrestricted: h.batteryUnrestricted === true,
      manufacturer: String(h.manufacturer ?? ""),
      pausedWhenUnused: h.pausedWhenUnused === true,
    };
  } catch {
    return null;
  }
}

/** The on-device failure log (newest last), or null outside the app. Never throws. */
export async function diagLog(): Promise<string | null> {
  if (!isNative()) return null;
  try {
    return String((await Hbw.diagLog()).text ?? "");
  } catch {
    return null;
  }
}

export async function clearDiagLog(): Promise<void> {
  if (!isNative()) return;
  try {
    await Hbw.clearDiagLog();
  } catch {
    // nothing to clear
  }
}

/** Opens the phone's calendar editor with an event filled in (nothing is saved until the user does); false if it could not. */
export async function addCalendarEvent(e: {
  title: string;
  start: number;
  end: number;
  notes: string;
}): Promise<boolean> {
  if (!isNative()) return false;
  try {
    return (await Hbw.addCalendarEvent(e)).opened === true;
  } catch {
    return false;
  }
}

/** Offers a PNG (base64, no "data:" prefix) to the system share sheet; false if it could not. Never throws. */
export async function shareImage(png: string): Promise<boolean> {
  if (!isNative()) return false;
  try {
    return (await Hbw.shareImage({ png })).shared === true;
  } catch {
    return false;
  }
}

/** Opens a system settings screen (the battery list, or this app's page); false if it could not. Never throws. */
export async function openSystemSettings(target: "battery" | "app"): Promise<boolean> {
  if (!isNative()) return false;
  try {
    return (await Hbw.openSystemSettings({ target })).opened === true;
  } catch {
    return false;
  }
}

/**
 * Asks the launcher to pin a widget (it shows its own confirmation, then opens
 * the widget's setup screen). True if the request was handed over; never throws.
 */
export async function requestPinWidget(kind: PinKind = "main"): Promise<boolean> {
  if (!isNative()) return false;
  try {
    return (await Hbw.requestPinWidget({ kind })).requested === true;
  } catch {
    return false;
  }
}

/**
 * Tells the native side that the status bar temperature or the rain countdown was switched, so it
 * posts or removes the notification now and makes sure the periodic refresh runs. Never throws.
 */
export function applyLiveNotifications(): void {
  if (!isNative()) return;
  Hbw.applyLiveNotifications().catch(() => {});
}

/**
 * Looks for a newer version of the app: quietly (the native side rate-limits it to twice a day and
 * honours the setting) or, with `force`, right now. Null outside the Android app or on any failure.
 */
export async function checkForUpdate(force = false): Promise<UpdateInfo | null> {
  if (!isNative()) return null;
  try {
    return await Hbw.checkForUpdate({ force });
  } catch {
    return null;
  }
}

/**
 * Starts downloading and installing the version the last check found: `started` (progress comes through
 * {@link onUpdateEvents}), `needs-permission` (Android's "install unknown apps" screen was opened) or `none`.
 */
export async function installUpdate(): Promise<
  "started" | "needs-permission" | "none" | "unavailable"
> {
  if (!isNative()) return "unavailable";
  try {
    return (await Hbw.installUpdate()).state;
  } catch {
    return "unavailable";
  }
}

export type UpdateStatus = {
  status: "downloading" | "verifying" | "installing" | "needs-confirmation" | "done" | "failed";
  detail: string | null;
};

/** Listens to an update in progress; returns the function that stops listening. */
export async function onUpdateEvents(handlers: {
  status: (s: UpdateStatus) => void;
  progress: (done: number, total: number) => void;
}): Promise<() => void> {
  if (!isNative()) return () => {};
  try {
    const a = await Hbw.addListener("updateStatus", handlers.status as (d: never) => void);
    const b = await Hbw.addListener("updateProgress", ((d: { done: number; total: number }) =>
      handlers.progress(d.done, d.total)) as (d: never) => void);
    return () => {
      void a.remove();
      void b.remove();
    };
  } catch {
    return () => {};
  }
}

/** What the user asked for by touching the "new version" notification, once; null when nothing. */
export async function takeUpdateRequest(): Promise<UpdateRequest | null> {
  if (!isNative()) return null;
  try {
    const request = await Hbw.takeUpdateRequest();
    return request.open ? request : null;
  } catch {
    return null;
  }
}

/** Calls back when that notification is touched while the app is running; returns the function that stops it. */
export async function onUpdateRequested(handler: () => void): Promise<() => void> {
  if (!isNative()) return () => {};
  try {
    const handle = await Hbw.addListener("updateRequested", handler as (d: never) => void);
    return () => void handle.remove();
  } catch {
    return () => {};
  }
}

/** The new version is on the screen, so the phone need not notify about it. */
export function updateSeen(): void {
  if (!isNative()) return;
  Hbw.updateSeen().catch(() => {});
}

/** Whether Android lets the app notify, without asking for it. */
export async function notificationsGranted(): Promise<boolean> {
  if (!isNative()) return false;
  try {
    return (await Hbw.notificationStatus()).granted;
  } catch {
    return false;
  }
}
