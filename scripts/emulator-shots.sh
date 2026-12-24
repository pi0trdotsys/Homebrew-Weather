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
SHOTS="full calm rain paper paper-sunny live-storm live-night live-sun live-sunset city wide wide-curve full-signals standard-signals no-data wide-paper wide-night temp-rain temp-quiet temp-cold temp-paper strip strip-sunny strip-night raining raining-tick raining-large-font raining-small wide-raining strip-raining"

# True when the picture is mostly white: the activity had not drawn yet (the widget screens are dark or cream, never white)
blank() {
  python3 - "$1" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("L").resize((54, 120))
px = list(im.getdata())
white = sum(1 for v in px if v > 245)
sys.exit(0 if white > len(px) * 0.5 else 1)
PY
}

for s in $SHOTS; do
  ok=0
  for attempt in 1 2 3; do
    adb shell am force-stop "$PKG"
    adb shell am start -n "$ACT" --es shot "$s" >/dev/null
    sleep $((2 + attempt * 2))
    adb exec-out screencap -p > "$OUT/$s.png"
    # a blank or tiny file means the activity crashed: fail loudly instead of uploading nothing useful
    test "$(wc -c < "$OUT/$s.png")" -gt 5000 || { echo "shot $s looks empty"; exit 1; }
    if blank "$OUT/$s.png"; then echo "shot $s was still blank (attempt $attempt)"; else ok=1; break; fi
  done
  test "$ok" = 1 || { echo "shot $s stayed blank"; exit 1; }
done
echo "took $(ls "$OUT" | wc -l) screenshots"
