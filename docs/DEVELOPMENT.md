# Development

[← back to the README](../README.md)

## Stack

`TanStack Start` `React 19` `Tailwind v4` `Capacitor` `Kotlin`

The web app (dashboard, settings) runs in Capacitor's WebView. The home-screen
widget, its background refresh and the notifications are native Kotlin under
`android/app/src/main/java/dev/pi0trdotsys/homebrewweather/widget/`. The two halves
share settings through Capacitor Preferences (`CapacitorStorage` SharedPreferences),
and the web app reaches the native side through one small Capacitor plugin,
`HbwPlugin` (`src/lib/native.ts`), which handles:

- reverse geocoding;
- notification permission;
- test notifications;
- refreshing widgets.

Weather comes straight from [Open-Meteo](https://open-meteo.com/); there is no backend.

## Run the web app

```bash
bun install
bun run dev:bun
```

`dev:bun` runs Vite on Bun's own runtime, so Node isn't needed. The plain `dev` and
`build` scripts are the ones Lovable runs; leave them as they are.

## Android

```bash
bun run build:capacitor
bunx cap sync android
cd android && ./gradlew assembleDebug
```

Unit tests:

```bash
cd android && ./gradlew testDebugUnitTest
```

Gradle does not treat `testdata/parity` as an input of the test task, so after editing a fixture
run `./gradlew cleanTestDebugUnitTest testDebugUnitTest` or it may say "up to date".
The dashboard has the same pieces as the widget: a scrubbable 24 h chart (`HourlyChart`, rain
columns, night bands, sun markers, temperature colour) and, under *./settings*, a city-contours
or skyline header (`CityBackdrop`, ports of `Terrain`/`Contours`/`Skyline`).

They cover:

- the widget's content rules;
- the rain windows, and how hard it rains (`RainAmountTest`);
- severe-weather warnings (`SevereWeatherTest`);
- UV and gusts (`UvAndGustTest`);
- the places a widget cycles through (`PlacesTest`) and the app's saved cities (`AppCitiesTest`);
- the sun about to set or rise (`SunEventsTest`);
- high-contrast colours reaching WCAG AA (`HighContrastTest`);
- tips and "on this day" (`WellbeingTipsTest`, `OnThisDayTest`);
- the pixel font;
- the rebase of a stale forecast;
- the brief, the evening preview and rain-stop;
- both languages.

### Rules the web app mirrors

Three rules exist twice, in Kotlin and in TypeScript, and have to stay identical.
Nothing checks it automatically, so change both in the same commit:

| Rule | Native | Web |
|---|---|---|
| rain windows, intensity (drizzle < 0.5 mm/h, downpour ≥ 4), amounts | `RainWindow.kt` | `src/lib/rain-window.ts` |
| severe weather (hail, storm, gusts ≥ 75 km/h, heat ≥ 35 °C) | `SevereWeather.kt` | `src/lib/severe-weather.ts` |
| forecast rebased onto the real clock | `WeatherApi.rebasedTo` | `src/lib/rebase.ts` |
| "on this day": parsing, which event, how it is cut | `OnThisDay.kt` | `src/lib/on-this-day.ts` |
| which well-being tip situation applies | `WellbeingTips.situation` | `src/lib/wellbeing.ts` |
| saved cities: order, one live slot, cap of 8 | `AppCities.with` | `withCity` in `src/lib/settings.ts` |
| rain by the minute (15-minute steps) | `RainNowcast.kt` | `src/lib/rain-nowcast.ts` |

Severe warnings are deliberately plain-voiced whatever the tone setting says, and a
storm warning replaces the rain heads-up for that storm rather than doubling it.

What does check them is `testdata/parity/*.json`: one file per rule (`rain-window`, `severe-weather`,
`on-this-day`, `saved-cities`, `wellbeing-situation`, `rain-nowcast`, `temp-color`, `terrain`,
`contours`, `skyline`), each a list of
`{ name, input, expect }` cases read by **both** `bun test` (`src/lib/parity.test.ts`,
`rain-nowcast.test.ts`) and the JVM tests (`ParityTest.kt`). Changing a rule means changing its
fixture; a case one side fails is a real disagreement between the two implementations. A case only
one side can meaningfully run (air quality and pollen exist on the native side alone) is marked
as such in the fixture. CI runs both suites.

```bash
bun test
cd android && ./gradlew testDebugUnitTest
```

### City map background

Per widget (`WidgetBackdrop`, off by default). `Terrain` fetches a 24 x 12 elevation grid
(14 km wide) from Open-Meteo's elevation endpoint (3 calls of 100 points), once per 0.1°
cell, off the render path, and keeps it in `terrain_prefs`; a failure is not retried for ten
minutes because the free tier answers 429 when asked quickly. `WidgetBackdropArt` draws
contour lines (`Contours`, marching squares) where the relief is at least 40 m, and a skyline
made from the city's name (`Skyline`) otherwise — on flat land contours only trace noise in the
elevation model — and while the grid is still coming. Everything is the theme's colour at low
alpha, lower with high contrast, rendered at half size so RemoteViews carries little memory.

### Temperature colour, paper appearance, weather scene

- `TempColor` is the one cold-to-hot scale (-15 → #7a9bff, 0 → cyan, 22 → amber, 35 → red, linear
  between) used for the hero number, the 24 h curve and its labels. The same stops and the same
  rounding are in the web app, so a number is the same colour on both.
- `WidgetAppearance` (per widget: dark, paper, auto) decides a `Palette` for one render. Code asks
  the palette for a colour (`pal.color(R.color.…)`, `pal.dim(…)`, `pal.adapt(…)`) instead of the
  resource: on paper `HighContrast.darkenToContrast` keeps the hue and darkens it until it reaches
  4.5:1 against the paper (3:1 for the hero number and fine graphics). Auto is paper while
  `weather.isDay` and dark otherwise or when unknown. The palette is built per render and passed
  down, never global; the blink tick builds the same one. Backgrounds are separate drawables
  (`widget_background_paper_*`), icons have a light colour set (`PixelIcons.LIGHT_COLORS`).
- `WidgetScene` (the *weather* background, `WidgetBackdrop.SCENE`) draws rain, snow, a storm
  (rain, a flash on every fourth frame, a bolt) or stars from `Mulberry32` + the shared blink
  frame. Only precipitation animates, so on any other sky the 60 s tick neither renders nor
  sends a bitmap for it. Marks are pure data (`marks`, `bolt`) and tested; the drawing is checked
  in the debug harness.
- `WidgetBackdrop.LIVE` plays the same scene as a loop (`WidgetScene.loop`, `renderLoop`): 8 frames
  in a `ViewFlipper` (`widget_scene_flipper`, `autoStart`, `flipInterval` 500 ms) that the *launcher*
  flips while the widget is on screen, so there is no timer, alarm or wake-up of ours. The loop is
  seamless by construction (drops fall whole grid heights per loop, flakes sway whole cycles, stars
  glow whole sine periods; a storm flashes once per loop) and tested for that. Each render adds the
  frames with `RemoteViews.addView`; the bitmaps are half-size, so the whole set stays small. It is
  Every render starts by emptying the flipper (`removeAllViews`) and hiding the backgrounds: a launcher
  *reapplies* a new RemoteViews to the view it already has instead of inflating it again, and `addView` then
  stacks the new frames on the old ones, so a widget that went from sunny to snowing kept flipping through the
  sunny frames too. `adb shell am start -n <debug package>/.widget.WidgetPreviewDebugActivity --ez reapply true`
  reproduces the reapply and logs the frame count (tag `ReapplyCheck`; it should stay at 8). It is
  opt-in because a flipping widget costs the launcher some battery, and some launchers may ignore
  `ViewFlipper`; stars are left out on paper. Every sky has a scene in this mode (`liveKindOf`): rain,
  storm, snow, a sun with rays that alternate straight and diagonal and glints, drifting clouds
  (each row moves one repeat of its shape per loop, so it closes), mist bands, stars (with a passing
  cloud when partly cloudy). The still *weather* background keeps its old rule: precipitation and
  stars only.
- The meta line is a bitmap (`MetaLineArt` + `PixelFont`, which covers the Latin alphabet and
  Polish letters; anything else is folded or shown as `?`). `ic_launcher_monochrome` is the themed
  (Android 13+) launcher icon.

### Small widgets, status bar temperature, rain countdown

- `TempWidgetProvider` (1x1) and `StripWidgetProvider` (4x1) are separate providers sharing the main widget's
  fetch, cache, per-widget prefs (place, theme, appearance, opacity) and configure screen. Each is *one picture*
  the size of its footprint, drawn in the pixel font (`CompactWidgets`, layout in `CompactArt`, tested in
  `CompactArtTest`): no sp scaling, nothing clips. The 1x1 shows the temperature and, only if there is one
  that reads at scale 2 or more, a single readout (rain in N min, a warning); the strip adds the icon, the place,
  the sky, up to three readouts and the 24 h curve when it is wide enough. `buildRemoteViews` routes by
  `CompactWidgets.kindOf` (the provider class of the id), so the worker, the configure screen and alerts need
  no change; `allWidgetIds` covers all three kinds, `weatherWidgetIds` only the main one (the blink tick and the
  animated scene are its alone). The periodic worker stops only when no widget of any kind is left.
- `LiveNotifications` posts two ongoing, silent notifications from the places the app already runs:
  the **status bar temperature** (a white-on-transparent bitmap of the number in `PixelFont` as the small
  icon; opt-in; swiping it away turns the setting off through `StatusBarDismissReceiver`) and the **rain
  countdown** (`LiveRain.choose` picks the place where it rains now, else the nearest start within 60 minutes, from
  a forecast no older than 45 minutes; the clock is the system's own chronometer counting down to the start, so
  it ticks without us; on Android 16+ it also asks to be a "live update" with `android.requestPromotedOngoing`
  and gets a status bar chip). The channels are default importance with no sound, vibration or light: recent
  Android hides the icons of low-importance ("silent") notifications from the status bar, which defeats the
  point. While rain is near the worker re-checks every 10 minutes (`scheduleLiveRecheck`, append policy so
  it chains from inside a re-check). Settings: `settings:statusbar-temp-enabled` (off) and
  `settings:live-rain-enabled` (on), applied through `Hbw.applyLiveNotifications`.
- Checking it without waiting for rain: the debug build has a receiver,
  `adb shell am broadcast -n dev.pi0trdotsys.homebrewweather.debug/dev.pi0trdotsys.homebrewweather.widget.DebugLiveReceiver --es mode rain`
  (`rain`, `falling`, `dry`), which feeds the notifications a made-up Wrocław forecast.

### In-app updates

The app finds, downloads and installs its own new versions (`update/`): `AppVersion` (semver ordering,
`0.6.0-beta.20`), `ReleaseFeed` (GitHub's "list releases" answer → the newest release above the installed
version; betas only for someone already on a beta; the APK link must be under
`https://github.com/pi0trdotsys/Homebrew-Weather/releases/download/`), `UpdateChecker` (one GET of
`api.github.com/repos/<repo>/releases`, with a User-Agent naming only the feature and nothing about the person;
at most every 12 hours, 1 hour after a failure; one "new version" notification per version, with the changes since the installed one,
from `UpdateWorker`: work of its own, because the widgets' refresh runs only while a widget is placed; the rules are in
`UpdateWatch`; its button goes through `UpdateOpenActivity`, not exported, so no other app can start a download) and `UpdateInstaller` (download into the cache with a size cap, SHA-256 against the `digest` GitHub reports
for the asset, then package name, version, a version code above the installed one and the **same signing key**
before `PackageInstaller` is asked; Android still shows its confirmation, and asks once to allow installs from the app).
The screen is `UpdatePanel` in ./settings and `UpdateBanner` on the dashboard; the setting is
`settings:update-check-enabled` (on).

What a release has to look like for this to work: a tag that parses as a version (`v0.6.0-beta.21`), not a
draft, with an `.apk` asset in the project's own downloads (the Release workflow does exactly that). A debug build
skips the package, version and key checks (it is a different package with a different key), and can pretend to be an older
version: put `debug_installed_version` (say `0.6.0-beta.1`) in `shared_prefs/update_prefs.xml` of the debug app, then
`adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode update` posts the notification. The
real download-and-install can be tried from ./settings; Google Play Protect then offers to send the APK to Google for a
scan, which is not something to accept on a test device by reflex.

### The README pictures

`docs/img/` holds the pictures the README shows. The widgets in them are real: the debug build's
`WidgetPreviewDebugActivity` builds each from a made-up forecast through the production code and shows it
alone in a window (`--es shot <name>`; `--ez export true` renders them offscreen, which lets a few text
views go missing, so the window route is the one to use). `scripts/readme-shots.py` composes `hero.png`,
`looks.png` and `quiet.png` from them. The quick way, `--from tests/widget-baselines`, cuts the widgets out of the
reference screenshots of the Visual check, so it needs only Pillow. Without the option it drives a 480 dpi emulator
through all of them (its docstring says how to put English and the clean tone into the app's prefs first).
`app.png` and `app-forecast.png` are screenshots of the dashboard with a made-up winter forecast, and `notifications.png` the status bar chip and the two
notifications, made by hand: `adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode rain`
posts them from a made-up forecast. Keep other apps' notifications out of the crop.

### Rotation: which footprint, and the wide layout

A launcher reports four size options (portrait width and height, landscape width and height); `WidgetSize.fromOptions`
picks the pair for the current orientation, and that orientation is read from the *display's real size*
(`WidgetSize.isPortrait`), not from the app context's configuration, which learns of a rotation after the host has
already reported the new sizes — reading it stale drew the widget for the landscape footprint after turning back to
portrait. A size change is also looked at once more 700 ms later. A footprint that is wide and short
(`CompactArt.isWide`: at least 400 dp, 2.6 times as wide as tall, under 140 dp tall: a 4x2 turned landscape) is drawn
by `CompactWidgets.drawWide` instead of the tall layout, which can only shrink its type to fit the height: the strip's
icon, temperature, place and sky on the left, the next four days as columns on the right. The size is re-read on every
render, so portrait brings the tall layout back. Partial updates that target the tall layout's views (the blink tick, the
"refreshing" spinner) skip a widget that is in the wide or small layouts.

### Rain by the minute, pollen, official warnings

All three ride on the refresh the widget already makes; `WeatherRepository` fetches them together,
*before* anything evaluates notifications (they used to be fetched after, so the air-quality
figure never reached the alerts).

- **Nowcast** (`RainNowcast`): Open-Meteo's `minutely_15` precipitation, 12 steps. A step is wet
  from 0.1 mm. Rain within 30 minutes (and at least 0.3 mm in that spell) is the heads-up;
  the hero says "deszcz za ok. 10 min" up to an hour ahead. When rain is expected further out,
  `WeatherWorker.scheduleRecheck` looks again in 12 minutes instead of waiting for the next
  scheduled refresh.
- **Pollen** (`Pollen`): counts from the air-quality call, Europe only. The "high" lines per kind
  are this app's own, not a medical scale.
- **IMGW** (`ImgwWarnings`, `PolandCounty`): the open-data feed lists warnings by county TERYT
  code. A place is matched to a county once per ~5 km cell through OpenStreetMap's Nominatim
  (identifying User-Agent, one request per cell, cached for good), and only inside Poland. An
  official warning for a hazard suppresses the derived notification for the same hazard.

### Alerts for every place

State and notification ids are scoped per (widget, place) (`WeatherNotifier.scopeOf`). The worker
checks the places a widget holds but isn't showing for the time-critical alerts only (rain,
storms, official warnings: `evaluate(..., criticalOnly = true)`); the brief, temperature, air
quality, UV and gust alerts stay with the place on show.

### Backup

`allowBackup` is off: saved cities and settings (a location history, in effect) stay on the
phone. The cost is that a new phone starts without them.

### Places

A widget holds up to five places (`Places.kt`, stored per widget by `WidgetPrefs`).
The header cycles them on tap; the setup screen adds and removes them. Cached
forecasts are keyed per place, so a widget never falls back to another place's
forecast offline, and switching places renders without firing notifications
(`WeatherNotifier.primeState` brings the edge-triggered state up to date silently).

### Outdoor temperature for Kropi

`OutdoorExportProvider` is a read-only ContentProvider that hands the user's other app, Kropi
(`com.kropi.hydration`), the outdoor temperature the widget already has cached. The two apps are
signed with different keys, so no signature permission is possible: the provider is exported with
**no permission**, and therefore exposes only numbers. It deliberately carries **no location**: no
place name, no coordinates, no time zone. Do not add any.

- Authority: `${applicationId}.export`, i.e. `dev.pi0trdotsys.homebrewweather.export` (release) and
  `dev.pi0trdotsys.homebrewweather.debug.export` (debug).
- `content://<authority>/outdoor`, `query()` only (insert, update and delete throw
  `UnsupportedOperationException`); any other URI returns null.
- One row, columns in this order: `temp_c` (REAL, now, in °C), `max_c` and `min_c` (REAL, today's
  forecast, NULL if the forecast has no entry for today), `updated_at` (LONG, epoch ms the forecast
  was cached, 0 for a cache that predates the timestamp).
- Zero rows (same columns) when there is no widget, no cache or no current temperature.
- The forecast is rebased to the real clock (`WeatherData.rebasedTo`), so a stale cache does not report
  last night's value. Among all widgets, the cache written most recently wins
  (`WidgetPrefs.getCachedWeatherUpdatedAt`; the pure logic is `OutdoorTemperatureExport`).

```bash
adb shell content query --uri content://dev.pi0trdotsys.homebrewweather.debug.export/outdoor
```

### Language

Every native string lives in `Lang.kt` (`PlTexts` / `EnTexts`); every web string in
`src/lib/i18n.ts`. The setting is shared (`settings:lang`), and unset it follows the
device.

### Footer: joke, tip or this day

`settings:footer-source` (`joke` / `wellbeing` / `history`) picks what the widget footer and
the dashboard line say. Tips are `WellbeingTips.kt` (one pool per situation, same 50-character
ceiling as the jokes, checked by `WellbeingTipsTest`) and, like the jokes, are generated into
`src/lib/wellbeing.generated.ts` by `bun scripts/gen-jokes.ts`, which CI diffs. "On this day"
is a real Wikipedia event: English from Wikimedia's curated feed, Polish from the Polish
Wikipedia's day page (the feed has no Polish). It is fetched once a day and cached
(`on_this_day_prefs`), a failure is not retried for 30 minutes, and a miss falls back to a joke.

### Joke pools

The Kotlin pools (`CleanJokes.kt`, `SigmaJokes.kt`, `EnJokes.kt`) are the source of
truth, because the widget footer has a hard 50-character limit that the tests enforce.
After editing any of them, regenerate the web copy:

```bash
bun scripts/gen-jokes.ts
```

CI fails if `src/lib/jokes.generated.ts` is out of date.

The library is deliberately large (about 500 lines per voice and language: Polish *sigma*, Polish
*clean*, English *sigma*, English *clean*, plus 180 well-being tips per language). Each weather kind
and *night* has about 50-60 lines; five contextual pools are mixed in beside the weather's own when
they apply: `hot` (28 C and up), `cold` (2 C and down), `monday`, `friday` and `weekend`. A hot
Friday night in the rain draws from five pools at once.

Which line is shown is `LinePicker` (mirrored in `src/lib/line-picker.ts`, cases in
`testdata/parity/line-picker.json`): every round of `size` hours is a fresh seeded shuffle of the pool,
so each line is seen once before any returns, in a different order each round, and never twice in
a row. The old rule (`pool[hour % size]`) brought a 12-line pool back every 12 hours, always at the
same two hours, which is what made the footer feel doubled. The widget adds a per-widget offset to the
hour, so two widgets don't say the same thing at once.

Writing new lines: at most 50 characters, no `"`, `\` or `$`, no line twice anywhere in a library
(`JokeLibraryTest` fails on a repeat, a short pool or a missing context pool), Polish pools in lower
case, English *clean* in sentence case, English *sigma* in lower case. Vary the shape (imperatives,
observations, fake log lines, questions) rather than repeating one gag, and keep context pools free of
any specific weather since they are mixed with every kind.

### Signals: climate, air station, night sky, activity, commute

Five optional lines that reach the widget as readouts (`WidgetContent.signalReadouts`) and, for the trip, as a
notification. Each has a switch in the app (`settings:climate-enabled`, `smog-enabled`, `night-sky-enabled`,
`activity`, `commute-*`); `Extras` carries them into `WidgetContent.build`.

- **`ClimateNormals`** — the usual high for the date is the mean of the last ten years of Open-Meteo's archive, +-3 days
  around it, fetched once per half-degree cell per year (`climate_prefs`). "First frost" compares today's minimum with the
  minimums since 1 August (forecast API, `past_days=92`), claimed only from September to 1 December, cached per day. The
  line appears at +-6 degrees from the usual.
- **`Smog`** — GIOŚ's v1 API (`api.gios.gov.pl/pjp-api/v1/rest`; the old `/rest` paths were withdrawn in June 2025). One
  `station/findAll?size=500` request returns all stations (cached 30 days); `aqindex/getIndex/{id}` is asked for up to three
  stations within 30 km. Index 0-5; the standard density shows it from 3 ("satisfactory"), the full density always. Poland only.
- **`NightSky`** — moon phase from the mean synodic month (good to about a day); "stargazing" needs dark, clear now and for the
  next three hours, and a moon under 30 % lit.
- **`ActivityWindow`** — the longest stretch of today's remaining daylight hours that is dry, calm and in a comfortable
  temperature range for the chosen activity (profiles in the object); ties go to the one nearest the ideal temperature.
- **`CommuteAlert`** — once a day per place, in the 90 minutes before the trip, if any trip hour is wet; sent by
  `WeatherNotifier.checkCommute` on the rain channel.

All of it is pure logic with tests in `SignalsTest`; the network and the cache are the thin edges.

### Versioning

`versionName` is read from `package.json`, the same field the dashboard displays
(`src/lib/version.ts`). `versionCode` lives in `android/app/build.gradle` and must go up
with every release.

### Release signing

Release builds are signed with a dedicated key rather than the SDK's debug
keystore. The debug keystore gets regenerated whenever it goes missing, and when it
does the signature changes silently, so Android refuses to update an installed build.
Copy [`android/keystore.properties.example`](../android/keystore.properties.example)
to `android/keystore.properties`, point it at your own keystore, then:

```bash
cd android && ./gradlew assembleRelease
```

Without that file the build still works, but it produces an unsigned APK. Both the
keystore and `keystore.properties` are gitignored. Never commit them.

The key in use since beta.12 was generated once (`homebrew-weather-release.jks`, alias
`homebrew-weather`, RSA 4096, valid 10 000 days) and a copy lives in the repository's
Actions secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. GitHub secrets can't be read back, so
**the secrets are not a backup**: keep the `.jks` and its password somewhere that
survives this machine. Older beta.8–beta.11 builds were signed with a different key;
that is why updating from them needs one uninstall. (Secrets named `RELEASE_*` also
exist in the repo; nothing uses them.)

### Verify a release

Every release built by the Release workflow carries a build provenance attestation for the APK (who built
it, from which commit and workflow) and a CycloneDX SBOM next to it
(`homebrew-weather-vX.Y.Z.sbom.cdx.json`, the installed JavaScript packages; Gradle dependencies are not
in it). Download the APK and check it:

```bash
gh attestation verify homebrew-weather-vX.Y.Z.apk --repo pi0trdotsys/Homebrew-Weather
```

The attestation is made only for a tag build, not for a manual run. The signing itself is unchanged. Before
signing, the workflow's first step checks that the four secrets above exist and names any that do not.
To try the workflow without publishing, run it by hand from the Actions tab ("Run workflow"): it checks
the secrets, builds, signs and verifies the APK and leaves it as an artifact; it publishes and attests nothing.

### Debug build and widget harness

Debug builds carry a `.debug` application id. They install *next to* a release build
as "Homebrew Weather (debug)", so development never disturbs the widget on your home
screen. The debug app includes a widget preview harness showing:

- every icon;
- the widget at a range of sizes and densities;
- three data sets: a calm day, an eventful day, and an evening with rain and a storm
  pinned to later days.

```bash
adb shell am start -n dev.pi0trdotsys.homebrewweather.debug/dev.pi0trdotsys.homebrewweather.widget.WidgetPreviewDebugActivity
```

### Radar

`./radar` (`src/routes/radar.tsx`, `src/components/RadarMap.tsx`, logic and tests in `src/lib/radar.ts`) plays the last two
hours of rain radar around the saved place: 13 frames, ten minutes apart, with a slider, play/pause and zoom 5-8.

- **Frames:** RainViewer's public index (`api.rainviewer.com/public/weather-maps.json`) and 256 px tiles. The index is parsed
  defensively (`parseIndex` refuses any host but `*.rainviewer.com` and any path with odd characters, since both end up in image
  URLs). Its colours are fixed on the free service, so the legend shows the service's own light-to-heavy ramp; its short
  forecast (`nowcast`) is empty at the moment, and is played if it ever returns.
- **Map:** OpenStreetMap's standard tiles, inverted and tinted green with a CSS filter. CARTO's keyless tiles were tried first
  and now return an "API KEY REQUIRED" picture instead of a map (`curl` still says 200: look at the image). OSM's policy is
  for light use; a view is 4-9 tiles, fetched when the page is opened. If the base tiles fail the radar still draws on dark.
- **Pixel look:** the view (512 world px square) is drawn at half size into a 256 px canvas and shown with
  `image-rendering: pixelated`; tiles go on whole pixels with 1 px overlap, or seams show.
- **Privacy:** tile requests carry tile numbers only (roughly the area), and only while the page is open; the page says so.
  The widget has no radar: a picture that size would be unreadable, and the RemoteViews budget is better spent elsewhere.

### Landscape: curve and footer

Beyond the four day columns, a wide widget (`layoutWide`) adds the next 24 hours as a curve between the text and the days
when the footprint is at least 4.2 times wider than tall, and the footer line across the bottom from 100 dp of height.
Neither is drawn when the room would crush the columns (`CompactArtTest`).

## CI

`.github/workflows/ci.yml` runs on every push to `main` and every pull request. It
checks three things:

- the web app typechecks;
- the joke pools match their Kotlin source;
- the widget's JVM tests pass (after `build:capacitor` and `cap sync`, since the
  Capacitor plugin module and the web bundle aren't committed).

`main` syncs straight into Lovable, so this is the first place a broken build shows up.

## Release checklist

Releases are cut by release-please (see [CONTRIBUTING.md](../CONTRIBUTING.md)): it opens a release
PR that bumps `version` in `package.json`, the manifest and the changelog, and the workflow adds
the `versionCode` bump. Do not edit those by hand.

1. Open the release PR (branch `release-please--...`) and check out its branch.
2. Build and test:

   ```bash
   bun run build:capacitor
   bunx cap sync android
   cd android && ./gradlew testDebugUnitTest assembleRelease
   ```

3. Install the APK on a phone over the previous release. It should update in place.
4. Refresh the README's widget screenshot from that phone (it needs the release
   widget on the current home screen page):

   ```bash
   powershell -ExecutionPolicy Bypass -File scripts/readme-widget-shot.ps1
   ```

5. Wait for CI on the release PR, then merge it.
6. Merging the release PR makes release-please create the tag and the GitHub release, and the
   `Release Please` workflow calls `.github/workflows/release.yml` for that tag (a tag made with
   the default token does not trigger tag-push workflows on its own). Only if release-please is
   unavailable, tag by hand and push the tag:

   ```bash
   git tag v0.6.0-beta.24 && git push origin v0.6.0-beta.24
   ```

   `.github/workflows/release.yml` runs the tests, builds and signs the APK with the key
   in the Actions secrets, refuses to publish unless it is signed with the release key
   (`EXPECTED_CERT_SHA256` in the workflow) and is the version the tag names, and attaches it
   to the release, creating the release with generated notes if there isn't one. Edit the
   notes afterwards, or write the release yourself first and the workflow will only add the
   APK. The tag must equal `v` + the `package.json` version (release-please keeps them in sync).

   Steps 2 and 3 on your own machine are still worth doing before tagging: the workflow
   proves the build and the signature, not that the update works on a real phone.

   **Run workflow** on the Actions tab (no tag) does everything except publish and leaves
   the APK as an artifact — the way to test the pipeline or the secrets. Without the
   workflow, `gh release create` with the APK you built locally does the same job.

## Widget internals

[`widget-spec.md`](widget-spec.md) covers:

- the size solver;
- the RemoteViews constraints it works around;
- the density rules ("show the exceptions, not the state");
- the real-device bugs that shaped all of the above.

## Radar background

`WidgetBackdrop.RADAR` (the "radar" button in the widget's setup screen) draws where it is raining around the place, behind the numbers.
`RadarBackdrop.kt` takes the newest past RainViewer frame, a 256 × 256 px window at zoom 7 centred on the place (1 to 4 tiles, about 190 km
across), and cuts it into 32 × 32 cells: dry, rain (any blue) or heavy (yellow to red). Only the cells are stored (`radar_prefs`, about a
thousand digits per place), never the tiles. As with `Terrain`, the network work is off the render path: `cached` answers at once,
`request` refetches behind it when the map is older than 25 minutes and redraws the widget; a map older than three hours is not drawn.
A failed fetch is not retried for ten minutes. RainViewer sees roughly where the place is, only for widgets that have this background.
The classifier is a heuristic over the colour scheme (blue is rain, red channel at or above 200 is heavy); `RadarBackdropTest` pins it.

## Widget health

Settings has a "widget health" panel (app only): placed widgets, age of the last refresh, battery optimisation, notifications and, on
makers with their own task killer, an autostart hint, each with a button to the right system screen. The facts come from
`HbwPlugin.widgetHealth`; the verdicts are `src/lib/widget-health.ts` (tested), thresholds 3 h (warn) and 12 h (stuck).

## Smog alert, reading hierarchy, pixel hero, pollen

- Smog alert: `Smog.alertDue` (station level 4 or 5, October to April, once a day); a toggle next to the smog readout.
- Bottom bar: `WidgetContent.hushed` keeps at most two readouts coloured, quietens the rest; red warnings are never quietened.
- Tall layout: `HeroTemp` draws the big temperature in the pixel font, whole-pixel cells sized from the solver's `heroTempSp`.
- Pollen timeline (app): `src/lib/pollen.ts`, Open-Meteo air-quality hourly counts for today, the same "high" lines as `Pollen.kt`;
  hidden outside Europe and out of season.
