#!/usr/bin/env python3
"""Rosie Home — <queries> gate (PERMANENT, never remove to get a build green).

Catches the S4.1 device-audit blocker (2026-11-28, audit R1): the manifest
had NO <queries> element at all, so on Android 11+ (API 30) package
visibility filtering silently hid every app except Rosie's own package
and two system-visible ones. The drawer listed 3 apps, the starter set
seeded 0/4, the Phone pill toasted "No phone app found", and the ring
resolved nothing — five symptoms, one missing manifest block.

What this checks, for a given module manifest + built APK:
  1. The source manifest contains a <queries> element with every intent
     the launcher resolves at runtime:
       MAIN + LAUNCHER (drawer / LauncherApps visibility)
       DIAL (Phone pill + starter set)
       SENDTO sms:  (ring Messages resolver)
       SENDTO smsto: (starter-set Messages resolver — a different code
                      path uses a different scheme)
       IMAGE_CAPTURE (starter set + ring Camera)
       SHOW_ALARMS (starter set + ring Clock)
       MAIN + APP_WEATHER (weather tap target)
     No QUERY_ALL_PACKAGES — <queries> is the narrow, Play-safe form.
  2. The merged manifest inside the APK actually contains those intent
     actions (string scan of the binary AndroidManifest.xml entry, in
     both UTF-16LE and UTF-8) — so a stale/shadowed manifest cannot slip
     through either.

Fails (exit 1) on any missing intent or any APK marker absent. Run in CI
after assembleDebug, next to the manifest-to-dex gate. No third-party
dependencies, stdlib only.

Usage:
    python3 tools/check_queries.py --manifest launcher/src/main/AndroidManifest.xml \
        --apk launcher/build/outputs/apk/debug/launcher-debug.apk --package com.rosie.home
"""

import argparse
import sys
import xml.etree.ElementTree as ET
import zipfile

ANDROID_NS = "http://schemas.android.com/apk/res/android"

# (action, category-or-None, data-scheme-or-None) required in <queries>.
REQUIRED = [
    ("android.intent.action.MAIN", "android.intent.category.LAUNCHER", None),
    ("android.intent.action.DIAL", None, None),
    ("android.intent.action.SENDTO", None, "sms"),
    ("android.intent.action.SENDTO", None, "smsto"),
    ("android.media.action.IMAGE_CAPTURE", None, None),
    ("android.intent.action.SHOW_ALARMS", None, None),
    ("android.intent.action.MAIN", "android.intent.category.APP_WEATHER", None),
]

# Strings that must appear in the merged (binary) manifest in the APK.
# MAIN/LAUNCHER are NOT markers — they also appear in the activity's
# intent-filters, so they cannot prove the <queries> block shipped.
APK_MARKERS = [
    "android.intent.action.DIAL",
    "android.intent.action.SENDTO",
    "smsto",
    "android.media.action.IMAGE_CAPTURE",
    "android.intent.action.SHOW_ALARMS",
    "android.intent.category.APP_WEATHER",
]


def manifest_queries(manifest_path):
    """All (action, category, scheme) triples declared under <queries>."""
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    found = []
    for queries in root.iter("queries"):
        for intent in queries.iter("intent"):
            actions = [
                e.get(f"{{{ANDROID_NS}}}name")
                for e in intent.iter("action")
            ]
            categories = [
                e.get(f"{{{ANDROID_NS}}}name")
                for e in intent.iter("category")
            ]
            schemes = [
                e.get(f"{{{ANDROID_NS}}}scheme")
                for e in intent.iter("data")
            ]
            for action in actions:
                for category in categories or [None]:
                    for scheme in schemes or [None]:
                        found.append((action, category, scheme))
    return found


def merged_manifest_bytes(apk_path):
    with zipfile.ZipFile(apk_path) as zf:
        try:
            return zf.read("AndroidManifest.xml")
        except KeyError:
            return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--package", required=True)
    args = ap.parse_args()

    failures = []

    declared = manifest_queries(args.manifest)
    if not declared:
        failures.append("  no <queries> element in the manifest at all")
        print("FAIL: manifest has no <queries> element")
    else:
        print(f"<queries> intents declared: {len(declared)}")
        for action, category, scheme in REQUIRED:
            if (action, category, scheme) not in declared:
                need = action
                if category:
                    need += f" + {category}"
                if scheme:
                    need += f" (scheme {scheme}:)"
                failures.append(f"  <queries> missing intent: {need}")
                print(f"FAIL: <queries> missing intent: {need}")
            else:
                print(f"OK:   <queries> has {action}"
                      + (f" + {category}" if category else "")
                      + (f" (scheme {scheme}:)" if scheme else ""))

    data = merged_manifest_bytes(args.apk)
    if data is None:
        failures.append("  no AndroidManifest.xml entry in the APK")
        print("FAIL: no AndroidManifest.xml entry in the APK")
    else:
        for marker in APK_MARKERS:
            if marker.encode("utf-16-le") in data or marker.encode("utf-8") in data:
                print(f"OK:   merged APK manifest contains {marker!r}")
            else:
                failures.append(f"  merged APK manifest lacks {marker!r}")
                print(f"FAIL: merged APK manifest lacks {marker!r}")

    if failures:
        print("QUERIES GATE FAILED:")
        print("\n".join(failures))
        print("Without <queries>, Android 11+ package visibility hides "
              "every app (S4.1: drawer 3 apps, seed 0/4, Phone toast, "
              "dead ring). Fix the manifest, do not remove this gate.")
        return 1
    print("QUERIES GATE PASSED")
    return 0


if __name__ == "__main__":
    sys.exit(main())
