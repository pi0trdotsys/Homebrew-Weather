<div align="center">

<img src="android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="">

# Homebrew Weather

**A pixel-art weather widget for Android that speaks up only when the sky has something to say.**

🇬🇧 English · [🇵🇱 Polski](README.pl.md)

[![CI](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml/badge.svg)](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/pi0trdotsys/Homebrew-Weather?include_prereleases)](https://github.com/pi0trdotsys/Homebrew-Weather/releases)
![Android 7+](https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white)
[![License](https://img.shields.io/github/license/pi0trdotsys/Homebrew-Weather)](LICENSE)
[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/Homebrew-Weather)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/Homebrew-Weather)

[**Download**](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest) · [Changelog](CHANGELOG.md) · [For developers](docs/DEVELOPMENT.md) · [Report a problem](https://github.com/pi0trdotsys/Homebrew-Weather/issues)

</div>

The forecast, minus the noise. On a settled day the widget is a temperature and the days ahead. When rain is twenty
minutes away, a storm is coming or the pollen is high, it adds one line about it, and then it goes quiet again. It looks
like an old terminal, with pixel icons and a CRT glow, and comes with a companion app in English and Polish.

```
01  ─  quiet by default            a calm day is a number and four days, nothing more
02  ─  three sizes                 4×2 · 4×1 strip · 1×1 temperature
03  ─  it speaks up                rain in 20 min. a storm. high pollen. then it stops talking
04  ─  made to be looked at        terminal, paper, a city behind the numbers, weather that moves
05  ─  yours alone                 no account, no ads, no tracking, no cloud
06  ─  updates itself, if you ask  a note when a new version is out, and one tap to install it
```

## Screenshots

<div align="center">

<img src="docs/img/hero.png" width="92%" alt="Homebrew Weather widgets in three sizes: a 4×2 with a four-day forecast and a 24-hour curve, 4×1 strips and 1×1 temperatures" />

<sub>the 4×2, the 4×1 strip and the 1×1, in the terminal and the paper look</sub>

</div>

## Features

- **Three widget sizes**: a 4×2 with four days ahead, a 4×1 strip and a 1×1 temperature. Resize each one freely.
- **Rain to the minute**: "rain in about 20 min", read from the 15-minute forecast, and a countdown in the status bar.
- **Warnings when they matter**: storms, hail, gales, extreme heat, bad air, high pollen, strong sun, and the official warnings of the Polish weather service, IMGW.
- **Rain radar**: the last two hours over your place as a looping pixel map in the app, or faintly behind the widget.
- **Two looks**: a light "paper" and a dark terminal, with optional moving backgrounds, Material You colours and a high-contrast mode.
- **Alerts for every place**: up to five places on one widget, a morning brief and quiet hours. Each alert can be switched off.
- **Companion app**: a 24-hour chart you can scrub through and a seven-day forecast, in Polish or English.
- **A last line of your own**: a joke, a well-being tip or something that happened on this day.
- **Updates from inside the app**: a notification lists what is new, and one tap downloads the new version, checks it and hands it to Android.
- **Private by default**: no account, no ads, no tracking, no backend.

## Getting started

### Install

1. Grab the **APK** from the [latest release](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest) and open it on your phone (Android 7 or newer).
2. Long-press your home screen → **Widgets** → **Homebrew Weather**, and pick a size. Or tap **add widget** in **./settings**.
3. Pick a city and a look. That is it. It refreshes on its own.

Want several places on one widget? Open its setup, switch on *add as another place*, and from then on tapping the city
name switches between them.

### Update

The app looks at this project's public list of releases at most twice a day, also in the background and with no widget on
the home screen. When a new version is out you get one notification with the list of changes and an **Update** button. In **./settings → updates** one tap downloads it, checks it, and hands it to Android, which asks you to confirm (the first
time it also asks to allow installs from the app). The check is on by default and can be switched off there; the button
still works.

> **Updating from beta.11 or earlier?** Uninstall the old version once, then install: beta.12 is signed with a
> new key, and Android will not replace an app signed with a different one. From beta.12 onwards, new versions
> install right over the top and your widgets stay put.

### Verify the download

Releases built after v0.6.0-beta.24 carry a build provenance attestation for the APK (who built it, from which commit and
workflow). With [GitHub CLI](https://cli.github.com/) 2.49.0 or newer, download the APK and run:

```bash
gh attestation verify homebrew-weather-vX.Y.Z.apk --repo pi0trdotsys/Homebrew-Weather
```

Success means the file is byte for byte what this repository's release workflow built. The CycloneDX SBOM next to it
(`homebrew-weather-vX.Y.Z.sbom.cdx.json`) is attached as a plain file and is not attested. More in
[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md#verify-a-release).

### Build from source

You need [Bun](https://bun.sh/), and for the Android app also JDK 21 and the Android SDK.

```bash
bun install
bun run dev:bun                             # the app in a browser

bun run build:capacitor                     # the Android app
bunx cap sync android
cd android && ./gradlew assembleDebug
```

## Quiet until it matters

A settled day is a temperature and the days ahead. Turned on its side, a wide widget adds the next 24 hours as a curve and
a line of its own along the bottom. The widget adds a line only when it has earned one: **rain in twenty minutes**, a
**storm**, **high pollen**, a **warning** from the weather service. Then it goes quiet again.

<div align="center">

<img src="docs/img/quiet.png" width="92%" alt="Two 4×2 widgets side by side: one says that rain is about 25 minutes away, the other shows an ordinary sunny day on the light paper look" />

<sub>a rain heads-up &nbsp;·&nbsp; an ordinary sunny day</sub>

</div>

```
rain, to the minute       "rain in about 20 min", read from the 15-minute forecast
rain, in its day          today up top, other days under their column: ▽ 7–19
how much, not just if     "downpour 15–19" or "drizzle", with the millimetres
the next 24 hours         one line: temperature, rain, the night, sunrise and sunset
warnings, not jokes       storm, hail, gale, extreme heat: plain and immediate
official warnings         the Polish IMGW's, beside the ones worked out from the forecast
the evening before        frost, heat, strong wind or a storm tomorrow
black ice and fog         wet roads about to freeze, a foggy morning
air, pollen, UV, gusts    only when they are high enough to matter
the sun                   "sunset in 40 min", only in that last hour
against the usual         "8° warmer than usual", "first frost of the season"
the air, as measured      the nearest state station's index, in Poland, when it turns bad
the sky at night          full and new moon, and a clear dark night worth looking up at
a good window             "good window for a run: 18-19" (running, cycling, drying laundry)
on your way               a warning timed to the trip you choose, in the hour and a half before; the way back too
the radar                 the last two hours of rain over your place, as a looping pixel map in the app
the radar background      where it is raining around the city, faint behind the widget (opt-in per widget)
widget health             is it refreshing, battery, notifications, autostart: with buttons to the right screens
the pollen timeline       when today will be worst, per species, with the "high" line drawn across
```

## Three sizes

Pick the one that fits your screen, and resize it freely.

```
4×2   the whole picture     today, the next days, a 24-hour curve, the exceptions   (minimal · standard · full)
4×1   a strip               icon, temperature, the place, the sky, and the next 24 hours
1×1   just the number       the temperature in its colour (cyan to amber to red) and one line when it matters
```

The temperature keeps one colour scale everywhere, on the widget, the curve and the app, so a glance tells you cold from
warm before you read a digit. Tap any widget to open the app on its city; on the 4×2, tap a day to see its hours.

## Made to be looked at

<div align="center">

<img src="docs/img/looks.png" width="92%" alt="Six 4×2 widgets: the light paper look, a storm with rain streaks, a golden sunset, a clear night with stars and the moon, a sunny day, and a skyline behind the numbers" />

<sub>paper &nbsp;·&nbsp; a storm &nbsp;·&nbsp; a sunset &nbsp;·&nbsp; a clear night &nbsp;·&nbsp; a sunny day &nbsp;·&nbsp; the city behind it</sub>

</div>

```
paper or terminal         a light "paper" look for a bright wallpaper, the dark terminal, or paper by day and dark by night
a city behind the numbers terrain contours of where you are, or a pixel skyline on flat land
weather that moves        rain falls, storms flash, snow drifts, the sun glints, clouds drift, fog slides, stars twinkle
Material You              your phone's own accent colours, on Android 12 and up
high contrast             brighter secondary text, in the app and on the widget
```

The moving backgrounds are opt-in per widget, so a quiet home screen stays quiet.

## In the status bar

<div align="center">

<img src="docs/img/notifications.png" width="62%" alt="A status bar chip counting down to the rain, and two notifications: rain in about 15 minutes, and the current temperature" />

</div>

```
rain countdown            "rain in about 10 min", ticking down by itself, until the rain has stopped
                          on Android 16 and newer it is a live update with a chip in the status bar
temperature in the bar    a small pixel number up there, if you want it (off by default)
a quick settings tile     the temperature and today's high and low, one swipe down
a heads-up before rain    and one before a long spell is about to stop
a morning brief           one summary instead of five alerts; optionally tomorrow in a line each evening
quiet hours               the day's alerts wait for the morning; rain, storms and warnings still ring
```

Alerts follow every place a widget holds, not just the one on show, and each one can be switched off in **./settings**.
Warnings about storms, hail, gales and extreme heat are always plain and immediate.

## The app

<div align="center">

<img src="docs/img/app.png" width="34%" alt="The dashboard: saved cities, one degree with snow expected from 16:00, and a 24-hour chart with the night shaded and the snow marked" />
&nbsp;
<img src="docs/img/app-forecast.png" width="34%" alt="Further down the dashboard: the seven-day forecast and the details of the current weather printed like a terminal command" />

</div>

The widget's home. A scrubbable 24-hour chart with the night shaded and the sunrise and sunset marked, the seven-day
forecast, and, if you like, a skyline or the terrain of your city behind it. Below them: the weekend with its best hours for
a run, a ride and laundry, how accurate the forecast has been, and the last 12 months in weather. **./settings** is where you
choose the language (polski or english), the tone, when the brief arrives and how sensitive the alerts are.

## A line of its own

The last line of the widget is yours to choose:

```
a joke             clean or sigma: hundreds of lines in each voice, and none repeats until it has shown them all
                   (the rude tone keeps the sigma lines and makes the notifications crude)
a well-being tip   a glass of water, shade, a stretch, matched to the weather
on this day        a real event from history, from Wikipedia
```

Hot days, freezing ones, Mondays, Fridays and weekends each have lines of their own.

## Privacy

No account, no ads, no tracking, no server of ours, no cloud backup. Location is optional, a city name works too. The app
talks only to these services:

| Service | What for | What it gets |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/) | weather, air quality, pollen, climate, terrain, city search | coordinates of your places, the city name you search for |
| RainViewer | rain radar | numbers of map tiles, so roughly the area |
| OpenStreetMap | the map under the radar; Nominatim for a place name or the Polish county for IMGW warnings | numbers of map tiles; coordinates rounded to about 5 km |
| GIOŚ | smog, in Poland | the ids of the nearest stations |
| IMGW | official warnings, in Poland | no location |
| Wikipedia | "on this day" | no location |
| GitHub | new versions | no location |

On the phone, the name of the place you are in comes from Android itself.

## Tech stack

- **App**: TanStack Start, React 19, Tailwind v4 and Capacitor
- **Widget, background refresh, notifications and updates**: native Kotlin
- **Weather data**: Open-Meteo
- **Tooling**: Bun, and GitHub Actions for CI and releases

## Development

```bash
bun test                                          # the web app
cd android && ./gradlew testDebugUnitTest         # the widget
```

- `src/`: the app (dashboard, radar, settings)
- `android/app/src/main/java/dev/pi0trdotsys/homebrewweather/`: the widget, alerts and updates in Kotlin
- `testdata/parity/`: cases that both test suites read, so the app and the widget follow the same rules
- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md): how it all works, signing and releases

Pull requests are welcome; [CONTRIBUTING.md](CONTRIBUTING.md) lists the checks and the title format. Security problems go
through [SECURITY.md](SECURITY.md).

## Project status

Actively developed. The version is still below 1.0, so rough edges are expected;
[docs/STABLE.md](docs/STABLE.md) lists what has to be true for a stable release.

## License

MIT, see [LICENSE](LICENSE).
