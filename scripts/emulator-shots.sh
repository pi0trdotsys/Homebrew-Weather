#!/usr/bin/env bash
# Runs inside the emulator job (see .github/workflows/visual-check.yml), or by hand with an emulator or phone attached:
# installs the debug build and takes one screenshot per widget layout drawn by WidgetPreviewDebugActivity.
set -euo pipefail

PKG=dev.pi0trdotsys.homebrewweather.debug
ACT=$PKG/dev.pi0trdotsys.homebrewweather.widget.WidgetPreviewDebugActivity
OUT=shots
mkdir -p "$OUT"

adb install -r android/app/build/outputs/apk/debug/app-debug.apk

# the shot names are the ones the activity knows (its `shots` list)
SHOTS="full calm rain paper paper-sunny live-storm live-night live-sun live-sunset city wide wide-curve full-signals standard-signals no-data wide-paper wide-night temp-rain temp-quiet temp-cold temp-paper strip strip-sunny strip-night"

for s in $SHOTS; do
  adb shell am force-stop "$PKG"
  adb shell am start -n "$ACT" --es shot "$s" >/dev/null
  sleep 3
  adb exec-out screencap -p > "$OUT/$s.png"
  # a blank or tiny file means the activity crashed: fail loudly instead of uploading nothing useful
  test "$(wc -c < "$OUT/$s.png")" -gt 5000 || { echo "shot $s looks empty"; exit 1; }
done
echo "took $(ls "$OUT" | wc -l) screenshots"
