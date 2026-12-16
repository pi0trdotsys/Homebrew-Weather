#!/usr/bin/env python3
"""Compares the widget screenshots of the visual-check job with reference pictures.

usage: compare-shots.py SHOTS_DIR BASELINE_DIR [--report REPORT.md]

A shot passes when, against the same-named reference, the mean absolute difference per channel is at most MEAN_MAX and
at most CHANGED_MAX of its pixels differ by more than PIXEL_MIN (anti-aliasing and the clock move a few). The live
backgrounds ("live-*") move on their own (stars, flakes, the moon, the time of day), so they are listed but never fail.
With no reference directory yet nothing can fail: the run says so and exits 0, and the shots uploaded by the job are the
candidates to commit as the first references. Needs Pillow.
"""
import os
import sys

from PIL import Image, ImageChops

MEAN_MAX = 3.0
CHANGED_MAX = 0.02
PIXEL_MIN = 40
SOFT_PREFIXES = ("live-",)


def diff(a_path, b_path):
    a = Image.open(a_path).convert("RGB")
    b = Image.open(b_path).convert("RGB")
    if a.size != b.size:
        return None
    d = ImageChops.difference(a, b)
    px = list(d.getdata())
    n = len(px) or 1
    mean = sum(sum(p) for p in px) / (3 * n)
    changed = sum(1 for p in px if max(p) > PIXEL_MIN) / n
    return mean, changed


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    shots, base = argv[1], argv[2]
    report = argv[argv.index("--report") + 1] if "--report" in argv else None
    lines = []
    failed = []
    if not os.path.isdir(base) or not any(f.endswith(".png") for f in os.listdir(base)):
        lines.append("No reference pictures yet: nothing to compare. Commit the uploaded shots as the baseline.")
        print("\n".join(lines))
        if report:
            open(report, "w").write("\n".join(lines) + "\n")
        return 0
    for name in sorted(f for f in os.listdir(shots) if f.endswith(".png")):
        ref = os.path.join(base, name)
        if not os.path.exists(ref):
            lines.append(f"NEW   {name}: no reference")
            continue
        r = diff(os.path.join(shots, name), ref)
        if r is None:
            status = "SIZE"
            ok = False
            detail = "different size"
        else:
            mean, changed = r
            ok = mean <= MEAN_MAX and changed <= CHANGED_MAX
            status = "ok  " if ok else "FAIL"
            detail = f"mean {mean:.2f}, changed {changed * 100:.2f}%"
        if not ok and name.startswith(SOFT_PREFIXES):
            status = "soft"
            ok = True
        lines.append(f"{status}  {name}: {detail}")
        if not ok:
            failed.append(name)
    for name in sorted(f for f in os.listdir(base) if f.endswith(".png")):
        if not os.path.exists(os.path.join(shots, name)):
            lines.append(f"GONE  {name}: a reference with no shot")
            failed.append(name)
    print("\n".join(lines))
    if report:
        open(report, "w").write("\n".join(lines) + "\n")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
