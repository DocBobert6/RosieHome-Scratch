#!/usr/bin/env python3
"""Pixel analysis for the Rosie Home wallpaper-blur experiment.

Measures, from a device screenshot (adb screencap PNG, 1080x2424):
  1. Step-edge 10-90% transition width on the W1 black/white edge behind
     the dock centre (default x=540), on a scanline through the dock's
     vertical centre, vs the same edge on a control scanline above the
     dock (same edge, no glass).
  2. Michelson contrast of the W1 4px checkerboard patch behind the dock
     vs the same patch above the dock.
  3. The same edge width on a scanline through the icons zone (y=1000) —
     the case-C whole-window discrimination (blurred there too = whole
     window is blurred, not just the dock).

Pass thresholds (experiment plan §3.2), both required:
  step-edge width behind dock >= 8 px (sharp = 1-3 px)
  checkerboard contrast behind dock <= 40% of the same patch outside

Usage:
  analyze_blur.py <screenshot.png> [--edge-x 540] [--dock-top 2203]
      [--dock-bottom 2382] [--width 1080] [--height 2424]
      [--out results.csv]
  The dock rect defaults match the app's documented geometry (68 dp bar,
  16 dp margins on a 1080x2424 screen). Take the exact dock rect from the
  screenshot's log panel (DOCK l,t,r,b) when it differs.

Dependencies: Pillow + NumPy only. No OpenCV.
"""
import argparse
import csv
import json
import os
import sys

import numpy as np
from PIL import Image


def luminance(img: np.ndarray) -> np.ndarray:
    """Rec. 709 luma as float64."""
    return (
        0.2126 * img[:, :, 0].astype(np.float64)
        + 0.7152 * img[:, :, 1].astype(np.float64)
        + 0.0722 * img[:, :, 2].astype(np.float64)
    )


def edge_width(scan: np.ndarray, edge_x: int, half: int = 40) -> dict:
    """10-90% transition width of the step edge at edge_x on one scanline.

    Black/white levels are taken from the scanline itself, from the flat
    regions either side of the edge. Crossings are linearly interpolated.
    Returns width in px plus the levels found. Width is None when the
    scanline has no usable step (e.g. the edge is not in frame).
    """
    x0 = max(0, edge_x - half)
    x1 = min(scan.shape[0], edge_x + half)
    seg = scan[x0:x1]
    if seg.size < 10:
        return {"width_px": None, "black": None, "white": None, "note": "segment too short"}
    lo = float(np.median(seg[:10]))
    hi = float(np.median(seg[-10:]))
    black, white = (lo, hi) if lo < hi else (hi, lo)
    if white - black < 20:
        return {"width_px": None, "black": black, "white": white,
                "note": "no step found (range %.1f)" % (white - black)}
    # Normalise so the step goes 0 -> 1 regardless of direction.
    norm = (seg - black) / (white - black)
    if lo > hi:
        norm = 1.0 - norm
    xs = np.arange(x0, x1, dtype=np.float64)

    def crossing(level: float):
        idx = np.where(norm >= level)[0]
        if len(idx) == 0:
            return None
        i = int(idx[0])
        if i == 0:
            return float(xs[0])
        y0, y1 = norm[i - 1], norm[i]
        if y1 == y0:
            return float(xs[i])
        return float(xs[i - 1] + (level - y0) * (xs[i] - xs[i - 1]) / (y1 - y0))

    x10 = crossing(0.10)
    x90 = crossing(0.90)
    if x10 is None or x90 is None:
        return {"width_px": None, "black": black, "white": white,
                "note": "crossing not found"}
    return {"width_px": round(float(x90 - x10), 2), "black": round(black, 1),
            "white": round(white, 1), "note": ""}


def michelson(patch: np.ndarray) -> float:
    """Michelson contrast (max-min)/(max+min) using p2/p98 for robustness."""
    lo, hi = np.percentile(patch, [2, 98])
    if hi + lo <= 0:
        return 0.0
    return float((hi - lo) / (hi + lo))


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("screenshot")
    ap.add_argument("--edge-x", type=int, default=540)
    ap.add_argument("--dock-top", type=int, default=2203)
    ap.add_argument("--dock-bottom", type=int, default=2382)
    ap.add_argument("--width", type=int, default=1080)
    ap.add_argument("--height", type=int, default=2424)
    ap.add_argument("--checker-x0", type=int, default=100)
    ap.add_argument("--checker-x1", type=int, default=440)
    ap.add_argument("--checker-above-y0", type=int, default=2060)
    ap.add_argument("--checker-above-y1", type=int, default=2160)
    ap.add_argument("--control-y", type=int, default=1900,
                    help="scanline y for the unblurred control (same edge, above dock)")
    ap.add_argument("--icons-y", type=int, default=1000,
                    help="scanline y through the icons zone (case C discrimination)")
    ap.add_argument("--out", default=None, help="append a CSV row to this file")
    args = ap.parse_args()

    img = Image.open(args.screenshot).convert("RGB")
    if img.size != (args.width, args.height):
        print(f"WARNING: screenshot is {img.size}, expected "
              f"{args.width}x{args.height} — geometry defaults may not apply",
              file=sys.stderr)
    arr = np.asarray(img)
    lum = luminance(arr)

    dock_cy = (args.dock_top + args.dock_bottom) // 2
    dock_edge = edge_width(lum[dock_cy, :], args.edge_x)
    ctrl_edge = edge_width(lum[args.control_y, :], args.edge_x)
    icons_edge = edge_width(lum[args.icons_y, :], args.edge_x)

    above = lum[args.checker_above_y0:args.checker_above_y1,
                args.checker_x0:args.checker_x1]
    behind = lum[dock_cy - 40:dock_cy + 40,
                 args.checker_x0:args.checker_x1]
    c_above = michelson(above)
    c_behind = michelson(behind)
    ratio = (c_behind / c_above) if c_above > 0 else None

    width_ok = dock_edge["width_px"] is not None and dock_edge["width_px"] >= 8
    contrast_ok = ratio is not None and ratio <= 0.40
    verdict = "BLURRED (pass)" if (width_ok and contrast_ok) else "SHARP (no blur)"

    result = {
        "screenshot": os.path.basename(args.screenshot),
        "edge_x": args.edge_x,
        "dock_centre_y": dock_cy,
        "edge_width_dock_px": dock_edge["width_px"],
        "edge_width_control_px": ctrl_edge["width_px"],
        "edge_width_icons_px": icons_edge["width_px"],
        "checker_contrast_above": round(c_above, 3),
        "checker_contrast_behind": round(c_behind, 3),
        "checker_contrast_ratio": round(ratio, 3) if ratio is not None else None,
        "edge_pass_ge8px": width_ok,
        "contrast_pass_le40pct": contrast_ok,
        "verdict": verdict,
    }
    print(json.dumps(result, indent=2))

    if args.out:
        new = not os.path.exists(args.out)
        with open(args.out, "a", newline="") as f:
            w = csv.DictWriter(f, fieldnames=list(result.keys()))
            if new:
                w.writeheader()
            w.writerow(result)
        print(f"appended to {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
