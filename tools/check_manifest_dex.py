#!/usr/bin/env python3
"""Rosie Home — manifest-to-dex gate (PERMANENT, never remove to get a build green).

Catches the S4 launch crash (2026-11-28): AndroidManifest.xml declared
android:name=".RosieApp" (com.rosie.home.RosieApp) but the Application
class lives at com.rosie.home.crash.RosieApp. The app died 30 times in
Application instantiation — ClassNotFoundException — before any activity,
Hilt, Room, or Haze code ever ran. CI never saw it because nothing checked
that manifest component names resolve to classes in the built dex.

What this checks, for a given module manifest + built APK:
  1. Every android:name on a component element (application, activity,
     activity-alias, service, receiver, provider) resolves to a fully
     qualified class name (relative ".Foo" / bare "Foo" resolved against
     --package; framework "android.*" names are skipped).
  2. That class's descriptor (Lcom/rosie/home/crash/RosieApp;) is present
     in one of the APK's classes*.dex files (dex string-pool scan).
  3. The merged manifest inside the APK actually contains the resolved
     application class name (UTF-16LE scan of the binary AndroidManifest.xml
     entry) — so a stale/shadowed manifest cannot slip through either.

Fails (exit 1) on any unresolved name. Run in CI after assembleDebug,
before the artifact upload. No third-party dependencies, stdlib only.

Usage:
    python3 tools/check_manifest_dex.py --manifest launcher/src/main/AndroidManifest.xml \
        --apk launcher/build/outputs/apk/debug/launcher-debug.apk --package com.rosie.home
"""
import argparse
import sys
import zipfile
import xml.etree.ElementTree as ET

ANDROID_NS = "http://schemas.android.com/apk/res/android"
COMPONENT_TAGS = {
    "application", "activity", "activity-alias",
    "service", "receiver", "provider",
}


def resolve(name, package):
    if name.startswith("."):
        return package + name
    if "." not in name:
        return package + "." + name
    return name


def manifest_names(manifest_path, package):
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    names = []
    for elem in root.iter():
        if elem.tag in COMPONENT_TAGS:
            name = elem.get(f"{{{ANDROID_NS}}}name")
            if name is None:
                continue
            if name.startswith("android."):
                continue  # framework class, not ours to resolve
            names.append((elem.tag, resolve(name, package)))
    return names


def dex_descriptors(apk_path):
    """All class descriptors present in the APK's dex files, found by
    scanning the dex string pool (descriptors are stored as MUTF-8)."""
    found = set()
    with zipfile.ZipFile(apk_path) as zf:
        dex_names = [n for n in zf.namelist()
                     if n.startswith("classes") and n.endswith(".dex")]
        if not dex_names:
            raise SystemExit(f"FAIL: no classes*.dex in {apk_path}")
        blobs = [zf.read(n) for n in dex_names]
    # Collect candidate descriptors by scanning for b'L' ... b';' tokens
    # bounded to plausible class-descriptor characters. A raw scan is
    # enough: descriptors are unique strings in the pool.
    import re
    pattern = re.compile(rb"L[a-zA-Z0-9_/$]+;")
    for blob in blobs:
        for m in pattern.finditer(blob):
            found.add(m.group(0).decode("ascii"))
    return found, len(dex_names)


def merged_manifest_has(apk_path, fqcn):
    """The merged binary manifest must contain the resolved application
    class name (stored UTF-16LE in binary XML)."""
    with zipfile.ZipFile(apk_path) as zf:
        try:
            data = zf.read("AndroidManifest.xml")
        except KeyError:
            return False
    return fqcn.encode("utf-16-le") in data


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--package", required=True)
    args = ap.parse_args()

    names = manifest_names(args.manifest, args.package)
    if not names:
        print("FAIL: no component android:name found in manifest")
        return 1
    descriptors, n_dex = dex_descriptors(args.apk)
    print(f"manifest components: {len(names)}  dex files: {n_dex}  "
          f"descriptors seen: {len(descriptors)}")

    failures = []
    for tag, fqcn in names:
        descriptor = "L" + fqcn.replace(".", "/") + ";"
        if descriptor not in descriptors:
            failures.append(f"  {tag} {fqcn} -> descriptor {descriptor} "
                            f"NOT FOUND in dex")
            print(f"FAIL: {tag} {fqcn} not in dex")
        else:
            print(f"OK:   {tag} {fqcn}")

    app_names = [fqcn for tag, fqcn in names if tag == "application"]
    for fqcn in app_names:
        if not merged_manifest_has(args.apk, fqcn):
            failures.append(f"  application {fqcn} NOT FOUND in merged "
                            f"APK manifest")
            print(f"FAIL: application {fqcn} not in merged APK manifest")
        else:
            print(f"OK:   application {fqcn} present in merged APK manifest")

    if failures:
        print("MANIFEST-TO-DEX GATE FAILED:")
        print("\n".join(failures))
        print("A manifest android:name that does not resolve to a class in "
              "the dex is a launch crash (S4: .RosieApp vs "
              ".crash.RosieApp). Fix the manifest name, do not remove "
              "this gate.")
        return 1
    print("MANIFEST-TO-DEX GATE PASSED")
    return 0


if __name__ == "__main__":
    sys.exit(main())
