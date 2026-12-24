# Going from beta to 0.6.0

The version is a prerelease (`0.6.0-beta.N`) because release-please is told to keep counting betas
(`release-please-config.json`: `"versioning": "prerelease"`, `"prerelease-type": "beta"`). Stable is a small change to that
file plus a short list of things to be true first.

## What has to be true first

- [ ] **Signing key is backed up outside this machine.** The release keystore (`homebrew-weather-release.jks`, see
      DEVELOPMENT.md, "Release signing") exists only locally, with the `ANDROID_*` secrets in GitHub. Lose it and nobody can
      update in place; users must uninstall first (as already happened between beta.11 and beta.12). Do this before stable.
- [ ] **The in-app updater is tested from the previous release to the new one** on a real phone: update banner, download,
      the "install unknown apps" switch, the installer, the app opening on the new version.
- [ ] **A clean install works**: no widget, no places, notification permission denied then granted, the Welcome screen,
      first widget pinned from the app, health panel green or explained.
- [ ] **Widgets on the launchers that matter**: at least HyperOS (the author's phone) and one near-stock Android. Each of
      the five widget kinds loads (the layout test catches a class RemoteViews refuses, not a launcher's own quirks).
- [ ] **The visual check ran** (Actions → "Visual check") and the screenshots were looked at: every layout, light and dark,
      paper and CRT.
- [ ] **Battery**: a day with widgets on and the radar alert enabled, in Android's battery usage, is not an outlier.
- [ ] **No open crashes** in the diagnostics log on the devices above for a week.
- [x] **Privacy page** (README and the in-app about) lists every outside host the app talks to: Open-Meteo (weather, air
      quality, pollen, city search), GIOŚ (smog), IMGW (warnings), RainViewer (radar), OpenStreetMap (map tiles, and Nominatim
      for place names), Wikipedia/Wikimedia ("on this day"), GitHub (updates).

### Checked in an emulator on 2026-12-24 (beta.39, Android 37, not a substitute for the phones above)

- Clean install, all permissions denied: the Welcome screen opens, city search and the first forecast work, no crash.
- First widget pinned from the app on the stock launcher, showing the live forecast.
- Notifications: denied (the settings say they are blocked and no alerts will come), then allowed (all test alerts arrived).
- All 24 widget layouts drew. By eye they match `tests/widget-baselines`; `compare-shots.py` cannot be used here, because the
  references come from Android 34 (different status bar and position) and the moon was full that night.
- Beta to stable: `ReleaseFeedTest` covers "someone on a beta is offered the stable that follows it".

## The change itself

1. In `release-please-config.json` set `"prerelease": false` and remove `"prerelease-type"`. **Keep `"versioning":
   "prerelease"`**: without it release-please bumps the numbers and keeps the suffix, so it would propose `0.6.1-beta.39` or
   `0.7.0-beta.39` (checked with release-please 17.13.1).
2. Commit it with the footer `Release-As: 0.6.0`. A `chore:` commit alone opens no release PR; the footer does, and says which
   version. If the PR is squashed, keep the footer in the squash message.
3. Merge that release PR once CI is green. The release workflow marks only tags containing `-` as prereleases, so `v0.6.0`
   is published as a normal release, and the updater (betas only for someone already on a beta) now offers it to everyone.
4. Replace the notes with the English write-up as for every release, listing what changed since the last stable (there is
   none yet: summarise the whole 0.6 line).

## After

Betas can continue as `0.7.0-beta.1` by setting `"prerelease": true` and `"prerelease-type": "beta"` again; the next feature commit then starts the
new line. Do not rewrite published history to "clean up" the betas: the project is connected to Lovable.
