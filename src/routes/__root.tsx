import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { I18nProvider } from "@/lib/i18n";
import {
  Outlet,
  Link,
  createRootRouteWithContext,
  useRouter,
  HeadContent,
  Scripts,
} from "@tanstack/react-router";
import { useEffect, type ReactNode } from "react";

import appCss from "../styles.css?url";
import { reportLovableError } from "../lib/lovable-error-reporting";
import { EasterEgg } from "../components/EasterEgg";
import { PowerOn } from "../components/fx/PowerOn";
import {
  applyContrast,
  applyStoredContrast,
  CONTRAST_BOOT_SCRIPT,
  watchSystemContrast,
} from "../lib/contrast";
import { loadHighContrastChoice } from "../lib/settings";
import { applyStoredAppTheme, applyAppTheme, loadAppTheme } from "../lib/app-theme";
import { loadSound } from "../lib/sound";
import { onUpdateRequested, takeUpdateRequest } from "../lib/native";
import { setUpdateRequest } from "../lib/update-request";

// Apply the remembered contrast before anything renders. The Capacitor build is
// a client-only render (nothing exists before this module runs), so this is
// already before the first paint; the server-rendered page gets the same rule
// from the inline script in <head> (see RootShell).
applyStoredContrast();
applyStoredAppTheme();

/** Settles the contrast mode from the stored setting, which is the source of truth. */
function ContrastBoot() {
  useEffect(() => {
    let cancelled = false;
    void loadHighContrastChoice().then((choice) => {
      if (!cancelled) applyContrast(choice);
    });
    const stopWatching = watchSystemContrast();
    return () => {
      cancelled = true;
      stopWatching();
    };
  }, []);
  return null;
}

/** Settles the app theme and the sound switch from their stored settings. */
function PreferencesBoot() {
  useEffect(() => {
    void loadAppTheme().then(applyAppTheme);
    void loadSound();
  }, []);
  return null;
}

/** The "new version" notification leads to the updates in ./settings, from a cold start and from a running app. */
function UpdateRequests() {
  const router = useRouter();
  useEffect(() => {
    let alive = true;
    let stop = () => {};
    const take = () =>
      void takeUpdateRequest().then((request) => {
        if (!request) return;
        setUpdateRequest(request);
        void router.navigate({ to: "/settings" });
      });
    take();
    void onUpdateRequested(take).then((off) => {
      if (alive) stop = off;
      else off();
    });
    return () => {
      alive = false;
      stop();
    };
  }, [router]);
  return null;
}

function NotFoundComponent() {
  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <div className="max-w-md text-center">
        <h1 className="font-display text-7xl crt-glow">404</h1>
        <h2 className="mt-2 text-lg uppercase tracking-widest">segfault: page not found</h2>
        <p className="mt-2 text-sm text-[color:var(--phosphor-dim)]">
          {"// this route was never committed"}
        </p>
        <div className="mt-6">
          <Link
            to="/"
            className="inline-flex items-center border border-[color:var(--phosphor)] px-3 py-1.5 text-sm uppercase tracking-widest hover:bg-[color:var(--phosphor)] hover:text-black"
          >
            cd ~/
          </Link>
        </div>
      </div>
    </div>
  );
}

function ErrorComponent({ error: rawError, reset }: { error: unknown; reset: () => void }) {
  const error = rawError instanceof Error ? rawError : new Error(String(rawError));
  console.error(error);
  const router = useRouter();
  useEffect(() => {
    reportLovableError(error, { boundary: "tanstack_root_error_component" });
  }, [error]);

  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <div className="terminal-box max-w-md p-5">
        <h1 className="font-display text-2xl text-[color:var(--crimson)] crt-glow">
          panic: stack overflow
        </h1>
        <pre className="mt-2 text-xs text-[color:var(--phosphor-dim)]">{error.message}</pre>
        <div className="mt-4 flex gap-2">
          <button
            onClick={() => {
              router.invalidate();
              reset();
            }}
            className="border border-[color:var(--phosphor)] px-3 py-1 text-sm uppercase hover:bg-[color:var(--phosphor)] hover:text-black"
          >
            retry()
          </button>
          <a
            href="/"
            className="border border-[color:var(--phosphor-dim)] px-3 py-1 text-sm uppercase hover:border-[color:var(--phosphor)]"
          >
            cd ~/
          </a>
        </div>
      </div>
    </div>
  );
}

export const Route = createRootRouteWithContext<{ queryClient: QueryClient }>()({
  head: () => ({
    meta: [
      { charSet: "utf-8" },
      // No "viewport-fit=cover": with it Capacitor draws the page under the clock and the navigation bar, and the page
      // leaves no room for them (capacitor-entry.html has the same line).
      { name: "viewport", content: "width=device-width, initial-scale=1" },
      { title: "Homebrew Weather — Pixel-art forecast for devs" },
      {
        name: "description",
        content:
          "Weather for developers. Pixel-art icons, green-phosphor terminal UI, programmer jokes, and an installable home-screen widget.",
      },
      { name: "theme-color", content: "#0a1a0a" },
      { name: "apple-mobile-web-app-capable", content: "yes" },
      { name: "apple-mobile-web-app-status-bar-style", content: "black" },
      { name: "apple-mobile-web-app-title", content: "brew-wx" },
      {
        property: "og:title",
        content: "Homebrew Weather — Pixel-art forecast for devs",
      },
      {
        property: "og:description",
        content:
          "Weather for developers. Pixel-art icons, green-phosphor terminal UI, programmer jokes.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary_large_image" },
    ],
    links: [
      { rel: "stylesheet", href: appCss },
      { rel: "manifest", href: "/manifest.webmanifest" },
      { rel: "icon", href: "/icon-512.png", type: "image/png" },
      { rel: "apple-touch-icon", href: "/icon-512.png" },
    ],
  }),
  shellComponent: RootShell,
  component: RootComponent,
  notFoundComponent: NotFoundComponent,
  errorComponent: ErrorComponent,
});

function RootShell({ children }: { children: ReactNode }) {
  return (
    <html lang="en" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: CONTRAST_BOOT_SCRIPT }} />
        <HeadContent />
      </head>
      <body>
        {children}
        <Scripts />
      </body>
    </html>
  );
}

function RootComponent() {
  const { queryClient } = Route.useRouteContext();

  return (
    <QueryClientProvider client={queryClient}>
      <I18nProvider>
        <div className="crt-flicker min-h-screen">
          <Outlet />
        </div>
        <div className="crt-scanlines" />
        <div className="crt-vignette" />
        <EasterEgg />
        <PowerOn />
        <ContrastBoot />
        <PreferencesBoot />
        <UpdateRequests />
      </I18nProvider>
    </QueryClientProvider>
  );
}
