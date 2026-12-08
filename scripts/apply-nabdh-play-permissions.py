#!/usr/bin/env python3
"""Separate the Google Play bundle's install policy from the direct APK."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
from verify_play_mode import PLAY_REVIEW, demo_enabled

ANDROID = "http://schemas.android.com/apk/res/android"
TOOLS = "http://schemas.android.com/tools"
NAME = "{" + ANDROID + "}name"
INSTALL = "android.permission.REQUEST_INSTALL_PACKAGES"
CALL_LOG = "android.permission.READ_CALL_LOG"


def permissions(path):
    return {
        node.get(NAME)
        for node in ET.parse(path).getroot()
        if node.tag in ("uses-permission", "uses-permission-sdk-23")
    }


def apply(root):
    library = root / "TMessagesProj"
    main_manifest = library / "src/main/AndroidManifest.xml"
    release_manifest = library / "config/release/AndroidManifest.xml"
    sdk23_manifest = library / "config/release/AndroidManifest_SDK23.xml"
    app = root / "TMessagesProj_App"
    play_manifest = app / "src/bundleAfatRelease/AndroidManifest.xml"
    gradle = app / "build.gradle"
    gradle_source = gradle.read_text(encoding="utf-8")
    play_flavor = '    productFlavors {\n        bundleAfat {\n            ndk {'
    default_min_sdk = '    defaultConfig {\n        minSdk 23\n'
    if gradle_source.count(play_flavor) != 1 or gradle_source.count(default_min_sdk) != 1:
        raise SystemExit("Pinned app flavor or minimum Android SDK changed")
    if INSTALL not in permissions(main_manifest) or CALL_LOG in permissions(main_manifest):
        raise SystemExit("Unexpected install or call-log declarations in upstream main manifest")
    if CALL_LOG in permissions(release_manifest):
        raise SystemExit("Unexpected call-log declaration in upstream release manifest")
    line = f'    <uses-permission android:name="{CALL_LOG}" />\n'
    data = sdk23_manifest.read_text(encoding="utf-8")
    if data.count(line) != 1 or play_manifest.exists():
        raise SystemExit("Pinned release permission layout changed")
    data = data.replace(line, "", 1)
    ET.fromstring(data)
    sdk23_manifest.write_text(data, encoding="utf-8")
    play_manifest.parent.mkdir(parents=True, exist_ok=True)
    play_manifest.write_text(
        f'<manifest xmlns:android="{ANDROID}" xmlns:tools="{TOOLS}">\n'
        f'    <uses-permission android:name="{INSTALL}" tools:node="remove" />\n'
        f'    <uses-permission android:name="{CALL_LOG}" tools:node="remove" />\n'
        '</manifest>\n',
        encoding="utf-8",
    )
    review_manifest = app / "src/bundleAfat/AndroidManifest.xml"
    if review_manifest.exists():
        raise SystemExit("Unexpected pinned Play flavor manifest")
    if demo_enabled():
        review_manifest.parent.mkdir(parents=True, exist_ok=True)
        review_manifest.write_text(
            f'<manifest xmlns:android="{ANDROID}">\n'
            '    <application>\n'
            f'        <meta-data android:name="{PLAY_REVIEW}" android:value="true" />\n'
            '    </application>\n'
            '</manifest>\n',
            encoding="utf-8",
        )
    gradle.write_text(gradle_source.replace(default_min_sdk,
        '    defaultConfig {\n        minSdk 24\n', 1), encoding="utf-8")
    manifest = main_manifest.read_text(encoding="utf-8")
    legacy_bluetooth = '<uses-permission android:name="android.permission.BLUETOOTH" />'
    if manifest.count(legacy_bluetooth) != 1:
        raise SystemExit("Pinned Bluetooth permission changed")
    main_manifest.write_text(manifest.replace(legacy_bluetooth,
        '<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />', 1),
        encoding="utf-8")
    print("PASS: direct APK and Play bundle both require minimum API 24")
    print("PASS: direct APK retains Android installer permission; only Play flavor removes it")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: apply-nabdh-play-permissions.py TELEGRAM_SOURCE")
    apply(Path(sys.argv[1]).resolve())
