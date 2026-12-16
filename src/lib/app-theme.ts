import { Preferences } from "@capacitor/preferences";

/**
 * The app's phosphor, in the colours the widget themes already have: green, amber, cyan, crimson. Applied as
 * `data-theme` on <html> (styles.css does the rest) and mirrored into localStorage so the first paint has it.
 */
export const APP_THEMES = ["green", "amber", "cyan", "crimson"] as const;
export type AppTheme = (typeof APP_THEMES)[number];
export const DEFAULT_APP_THEME: AppTheme = "green";

export const APP_THEME_KEY = "settings:app-theme";
const MIRROR = "brew-wx:app-theme";

export function parseAppTheme(raw: string | null | undefined): AppTheme {
  return (APP_THEMES as readonly string[]).includes(raw ?? "")
    ? (raw as AppTheme)
    : DEFAULT_APP_THEME;
}

export function applyAppTheme(theme: AppTheme): void {
  if (typeof document === "undefined") return;
  document.documentElement.dataset.theme = theme;
  try {
    localStorage.setItem(MIRROR, theme);
  } catch {
    // the choice still applies for this session
  }
}

export function applyStoredAppTheme(): void {
  let stored: string | null = null;
  try {
    stored = localStorage.getItem(MIRROR);
  } catch {
    // ignore
  }
  applyAppTheme(parseAppTheme(stored));
}

export async function loadAppTheme(): Promise<AppTheme> {
  const { value } = await Preferences.get({ key: APP_THEME_KEY });
  return parseAppTheme(value);
}

export async function saveAppTheme(theme: AppTheme): Promise<void> {
  await Preferences.set({ key: APP_THEME_KEY, value: theme });
  applyAppTheme(theme);
}
