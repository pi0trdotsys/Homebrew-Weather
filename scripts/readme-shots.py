#!/usr/bin/env python3
"""Regenerates the widget pictures in docs/img/ (hero, looks, quiet) from the debug build on an emulator.

    1. start an emulator (a 480 dpi one, so a dp is 3 px) and install the debug build
    2. put the settings the pictures should show in the app's prefs, for English and a mild footer:
         adb shell "run-as dev.pi0trdotsys.homebrewweather.debug sh -c 'cat > shared_prefs/CapacitorStorage.xml'" < prefs.xml
       (a <map> with settings:lang = en and settings:tone = clean)
    3. python3 scripts/readme-shots.py

Each picture is a real widget, built by the production code from the made-up forecasts in
WidgetPreviewDebugActivity, shown alone in a window (`--es shot <name>`), screenshotted and cropped. Needs
Pillow (pip install pillow). The app screenshot (app.png) and the notifications (notifications.png) are taken
by hand: see docs/DEVELOPMENT.md.
"""
import io
import os
import subprocess
import sys
import time

from PIL import Image

PKG = "dev.pi0trdotsys.homebrewweather.debug"
ACTIVITY = f"{PKG}/dev.pi0trdotsys.homebrewweather.widget.WidgetPreviewDebugActivity"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "img")
D = 3  # px per dp on the 480 dpi emulator
LEFT_DP, TOP_DP = 8, 90  # where WidgetPreviewDebugActivity puts the picture

# name -> (width dp, height dp); the same names as WidgetPreviewDebugActivity.readmeShots()
SHOTS = {
    "full": (368, 176), "rain": (368, 176), "paper": (368, 176), "paper-sunny": (368, 176),
    "live-storm": (368, 176), "live-night": (368, 176), "city": (368, 176),
    "temp-rain": (72, 72), "temp-quiet": (72, 72), "temp-cold": (72, 72), "temp-paper": (72, 72),
    "strip": (360, 72), "strip-sunny": (360, 72),
}


def screencap() -> Image.Image:
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, check=True).stdout
    return Image.open(io.BytesIO(png)).convert("RGB")


def capture(name: str, w: int, h: int) -> Image.Image:
    subprocess.run(["adb", "shell", "am", "force-stop", PKG], check=True)
    subprocess.run(["adb", "shell", "am", "start", "-n", ACTIVITY, "--es", "shot", name], check=True, capture_output=True)
    for _ in range(40):  # a cold start takes a few seconds; the window is black once it is up
        time.sleep(1.0)
        if screencap().getpixel((5, 1500)) == (0, 0, 0):
            break
    time.sleep(2.0)
    box = (LEFT_DP * D, TOP_DP * D, (LEFT_DP + w) * D, (TOP_DP + h) * D)
    shot = screencap().crop(box)
    if shot.getpixel((shot.width // 2, shot.height // 2)) == (250, 250, 250):
        raise RuntimeError(f"{name}: caught the splash screen, try again")
    return shot


def save(im: Image.Image, name: str) -> None:
    path = os.path.join(OUT, name)
    im.quantize(colors=160, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(path, optimize=True)
    print(f"{name}: {im.size[0]}x{im.size[1]}, {os.path.getsize(path) // 1024} KB")


def main() -> int:
    os.makedirs(OUT, exist_ok=True)
    shots = {name: capture(name, w, h) for name, (w, h) in SHOTS.items()}
    black = (0, 0, 0)

    hero = Image.new("RGB", (1104 + 48 + 216 * 2 + 24, 528 + 28 + 216 + 24 + 216), black)
    hero.paste(shots["full"], (0, 0))
    x0 = 1104 + 48
    for i, name in enumerate(["temp-rain", "temp-cold", "temp-quiet", "temp-paper"]):
        hero.paste(shots[name], (x0 + (i % 2) * 240, (i // 2) * 240))
    hero.paste(shots["strip"], (0, 528 + 28))
    hero.paste(shots["strip-sunny"], (0, 528 + 28 + 216 + 24))
    save(hero, "hero.png")

    looks = Image.new("RGB", (1104 * 2 + 24, 528 * 2 + 24), black)
    for i, name in enumerate(["paper", "live-storm", "live-night", "city"]):
        looks.paste(shots[name], ((i % 2) * (1104 + 24), (i // 2) * (528 + 24)))
    save(looks, "looks.png")

    quiet = Image.new("RGB", (1104 * 2 + 24, 528), black)
    quiet.paste(shots["rain"], (0, 0))
    quiet.paste(shots["paper-sunny"], (1104 + 24, 0))
    save(quiet, "quiet.png")
    return 0


if __name__ == "__main__":
    sys.exit(main())
