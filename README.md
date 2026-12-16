<div align="center">

<br/>

# homebrew&#8209;weather

**The forecast, minus the noise.**

<sub>A pixel-art weather widget for Android that speaks up only when the sky has something to say.</sub>

**Terminal-style weather app with pixel icons and CRT glow · Pogoda w stylu terminala z pikselowymi ikonami i poświatą CRT**

<br/><br/>

<img src="docs/img/hero.png" width="92%" alt="Homebrew Weather widgets: a 4×2 with a four-day forecast and a 24-hour curve, a 4×1 strip, and four 1×1 temperatures" />

<br/><br/>

[![Download APK](https://img.shields.io/badge/download-APK-33ff66?style=for-the-badge&labelColor=0a0f0a)](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest)
&nbsp;
[![beta](https://img.shields.io/github/v/release/pi0trdotsys/Homebrew-Weather?include_prereleases&style=for-the-badge&label=&color=0a0f0a&labelColor=0a0f0a)](https://github.com/pi0trdotsys/Homebrew-Weather/releases)

[![License](https://img.shields.io/github/license/pi0trdotsys/Homebrew-Weather)](LICENSE)
[![CI](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml/badge.svg)](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml)
[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/Homebrew-Weather)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/Homebrew-Weather)

<br/>

</div>

```
01  ─  quiet by default        a calm day is a number and four days, nothing more
02  ─  three sizes              4×2 · 4×1 strip · 1×1 temperature
03  ─  it speaks up            rain in 20 min. a storm. high pollen. then it stops talking
04  ─  made to be looked at     terminal, paper, a city behind the numbers, weather that moves
05  ─  yours alone              no account, no ads, no tracking, no cloud
06  ─  updates itself, if you ask  a note when a new version is out, and one tap to install it
```

<br/>

## Features

- Pixel-art Android home-screen widget in three sizes: 4×2, 4×1 strip and 1×1 temperature
- Speaks up only when needed: rain nowcast, storms, pollen, UV, gusts and warnings (including the Polish IMGW's)
- Light "paper" and dark terminal looks, optional moving backgrounds, Material You colours and a high-contrast mode
- Status-bar rain countdown (live update on Android 16+), morning brief and per-place alerts
- Companion app with a scrubbable 24-hour chart and a seven-day forecast, in Polish or English
- Optional last line on the widget: jokes, well-being tips or "on this day" events
- Private by default: no account, no ads, no tracking, no backend

## Tech stack

TanStack Start, React 19, Tailwind v4 and Capacitor for the app; native Kotlin for the widget, background refresh and notifications; weather data from Open-Meteo; Bun for tooling; GitHub Actions for CI and releases.

## Getting started

Install the APK as described under **get it** below. To work on the code (see [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)):

```bash
bun install
bun run dev:bun
```

<br/>

<div align="center">

### quiet until it matters

</div>

A settled day is a temperature and the days ahead. Turned on its side, a wide widget adds the next
24 hours as a curve and a line of its own along the bottom. The widget adds a line only when
it has earned one: **rain in twenty minutes**, a **storm**, **high pollen**, a **warning** from the weather
service. Then it goes quiet again.

<div align="center">

<img src="docs/img/quiet.png" width="92%" alt="Left: a widget saying rain in about 25 minutes. Right: an ordinary sunny day on the light paper look." />

<sub>a rain heads-up &nbsp;·&nbsp; an ordinary sunny day</sub>

</div>

<br/>

```
rain, to the minute       "rain in about 20 min", read from the 15-minute forecast
rain, in its day          today up top, other days under their column: ▽ 7–19
how much, not just if     "downpour 15–19" or "drizzle", with the millimetres
the next 24 hours         one line: temperature, rain, the night, sunrise and sunset
warnings, not jokes       storm, hail, gale, extreme heat: plain and immediate
official warnings         the Polish IMGW's, beside the ones worked out from the forecast
air, pollen, UV, gusts    only when they are high enough to matter
the sun                   "sunset in 40 min", only in that last hour
against the usual         "8° warmer than usual", "first frost of the season"
the air, as measured      the nearest state station's index, in Poland, when it turns bad
the sky at night          full and new moon, and a clear dark night worth looking up at
a good window             "good window for a run: 18-19" (running, cycling, drying laundry)
on your way               a warning timed to the trip you choose, in the hour and a half before
the radar                 the last two hours of rain over your place, as a looping pixel map in the app
the radar background      where it is raining around the city, faint behind the widget (opt-in per widget)
widget health             is it refreshing, battery, notifications, autostart: with buttons to the right screens
the pollen timeline       when today will be worst, per species, with the "high" line drawn across
```

<br/>

<div align="center">

### three sizes

</div>

Pick the one that fits your screen, and resize it freely.

```
4×2   the whole picture     today, the next days, a 24-hour curve, the exceptions   (minimal · standard · full)
4×1   a strip               icon, temperature, the place, the sky, and the next 24 hours
1×1   just the number       the temperature in its colour — cyan to amber to red — and one line when it matters
```

The temperature keeps one colour scale everywhere, on the widget, the curve and the app, so a glance tells
you cold from warm before you read a digit. Tap any widget to open the app on its city; on the 4×2, tap a day to see its hours.

<br/>

<div align="center">

### made to be looked at

</div>

<div align="center">

<img src="docs/img/looks.png" width="92%" alt="Four 4×2 widgets: a light paper look, a storm with rain streaks, a clear night with stars, and a skyline behind the numbers" />

<sub>paper &nbsp;·&nbsp; a storm &nbsp;·&nbsp; a clear night &nbsp;·&nbsp; the city behind it</sub>

</div>

<br/>

```
paper or terminal         a light "paper" look for a bright wallpaper, the dark terminal, or paper by day and dark by night
a city behind the numbers terrain contours of where you are, or a pixel skyline on flat land
weather that moves        rain falls, storms flash, snow drifts, the sun glints, clouds drift, fog slides, stars twinkle
Material You              your phone's own accent colours, on Android 12 and up
high contrast             brighter secondary text, in the app and on the widget
```

The moving backgrounds are opt-in per widget, so a quiet home screen stays quiet.

<br/>

<div align="center">

### in the status bar

</div>

<div align="center">

<img src="docs/img/notifications.png" width="62%" alt="A status bar chip counting down to the rain, and two notifications: rain in about 15 minutes, and the temperature" />

</div>

<br/>

```
rain countdown            "rain in about 10 min", ticking down by itself, until the rain has stopped
                          on Android 16 and newer it is a live update with a chip in the status bar
temperature in the bar    a small pixel number up there, if you want it (off by default)
a heads-up before rain    and one before a long spell is about to stop
a morning brief           one summary instead of five alerts; optionally tomorrow in a line each evening
```

Alerts follow every place a widget holds, not just the one on show, and each one can be switched off in **./settings**.
Warnings about storms, hail, gales and extreme heat are always plain and immediate.

<br/>

<div align="center">

### the app

</div>

<div align="center">

<img src="docs/img/app.png" width="34%" alt="The dashboard: Wrocław, -1 degrees, a 24-hour chart with the night shaded and the sun marked, and the seven-day forecast" />

</div>

<br/>

The widget's home. A scrubbable 24-hour chart with the night shaded and the sunrise and sunset marked,
the seven-day forecast, and, if you like, a skyline or the terrain of your city behind it. **./settings** is where you choose the
language (polski or english), the tone, when the brief arrives and how sensitive the alerts are.

<br/>

<div align="center">

### a line of its own

</div>

The last line of the widget is yours to choose:

```
a joke             clean, sigma or rude. hundreds of lines in each voice, and none repeats until it has shown them all
a well-being tip   a glass of water, shade, a stretch, matched to the weather
on this day       a real event from history, from Wikipedia
```

Hot days, freezing ones, Mondays, Fridays and weekends each have lines of their own.

<br/>

<div align="center">

### get it

</div>

1. Grab the **APK** from the [latest release](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest) and open it on your phone (Android 7 or newer).
2. Long-press your home screen → **Widgets** → **Homebrew Weather**, and pick a size. Or tap **add widget** in **./settings**.
3. Pick a city and a look. That is it. It refreshes on its own.

**Staying up to date.** The app looks at this project's public list of releases at most twice a day and tells you
once when a new version is out. In **./settings → updates** one tap downloads it, checks it, and hands it to Android,
which asks you to confirm (the first time it also asks to allow installs from the app). The check is on by default and
can be switched off there; the button still works.

Want several places on one widget? Open its setup, switch on *add as another place*, and from then on tapping the
city name switches between them.

**Verify the release.** Releases built after v0.6.0-beta.24 carry a build provenance attestation for the APK (who built it, from which commit and workflow). With [GitHub CLI](https://cli.github.com/) 2.49.0 or newer, download the APK and run:

```bash
gh attestation verify homebrew-weather-vX.Y.Z.apk --repo pi0trdotsys/Homebrew-Weather
```

Success means the file is byte for byte what this repository's release workflow built. The CycloneDX SBOM next to it (`homebrew-weather-vX.Y.Z.sbom.cdx.json`) is attached as a plain file and is not attested. Details: [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md#verify-a-release).

> **Updating from beta.11 or earlier?** Uninstall the old version once, then install: beta.12 is signed with a
> new key, and Android will not replace an app signed with a different one. From beta.12 onwards, new versions
> install right over the top and your widgets stay put.

<br/>

<div align="center">

<sub>

**private by default**: no account, no ads, no tracking, no server of ours, no cloud backup  
weather, air quality, pollen and city search from [Open-Meteo](https://open-meteo.com/) · smog from GIOŚ · official warnings from IMGW · radar from RainViewer · map tiles from OpenStreetMap · "on this day" from Wikipedia · new versions from GitHub · typefaces from Google Fonts  
coordinates go to the weather, air and radar services and, rounded to about 5 km, to OpenStreetMap's Nominatim (a place name, or the Polish county for IMGW warnings); the other hosts get no location  
location is optional, a city name works too · polski or english · still in beta, so rough edges are expected

<br/>

[for developers →](docs/DEVELOPMENT.md)

</sub>

</div>

## Project status

Active (still in beta).

## License

MIT - see [LICENSE](LICENSE).
