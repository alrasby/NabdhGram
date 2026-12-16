#!/usr/bin/env python3
"""Fail-closed Google Play AAB upload-key and artifact verification.

An AAB is not an installable APK. Google Play re-signs generated APK splits
using Play App Signing; this check confirms the *upload* certificate used
by the owner's Release pipeline, not the eventual Google signing key.
"""
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from verify_play_mode import PLAY_REVIEW, demo_enabled

ANDROID = "{http://schemas.android.com/apk/res/android}"
REVIEW_SAMPLE = "base/assets/nabdh-review-sample.zip"
PHOTO_VIDEO_PERMISSIONS = {
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VIDEO",
}
RESTRICTED_PERMISSIONS = {
    "android.permission." + name for name in (
        "REQUEST_INSTALL_PACKAGES", "READ_CALL_LOG", "MANAGE_EXTERNAL_STORAGE",
        "READ_SMS", "RECEIVE_SMS", "SEND_SMS", "QUERY_ALL_PACKAGES",
        "BIND_ACCESSIBILITY_SERVICE",
    )
} | PHOTO_VIDEO_PERMISSIONS


def declared_permissions(manifest):
    return {node.get(ANDROID + "name") for node in manifest
            if node.tag == "uses-permission" or node.tag.startswith("uses-permission-sdk-")}


def check_scoped_media_permissions(manifest):
    broad = PHOTO_VIDEO_PERMISSIONS & declared_permissions(manifest)
    if broad:
        raise ValueError("Broad photo/video permissions: " + ", ".join(sorted(broad)))


def check_minimum_sdk(manifest, minimum):
    sdk = manifest.find("uses-sdk")
    if sdk is None or sdk.get(ANDROID + "minSdkVersion") != str(minimum):
        raise ValueError(f"Merged manifest must declare minimum Android API {minimum}")
    return sdk


def check_review_entry(manifest, demo):
    entries = [node.get(ANDROID + "value") for node in manifest.findall("application/meta-data")
               if node.get(ANDROID + "name") == PLAY_REVIEW]
    if entries != (["true"] if demo else []):
        raise ValueError("Play demo metadata does not match the requested build mode")


def check_merged_manifest(path):
    manifest = ET.parse(path).getroot()
    sdk = check_minimum_sdk(manifest, 24)
    check_review_entry(manifest, demo_enabled())
    app = manifest.find("application")
    if manifest.get("package") != "net.nabdhserv.nabdhgram":
        raise ValueError("Wrong Play application ID")
    if sdk.get(ANDROID + "targetSdkVersion") != "36":
        raise ValueError("Play manifest must target the approved Android API 36")
    if app is None or app.get(ANDROID + "debuggable") == "true":
        raise ValueError("Expected a non-debuggable Play application")
    restricted = RESTRICTED_PERMISSIONS & declared_permissions(manifest)
    if restricted:
        raise ValueError("Restricted Play permissions: " + ", ".join(sorted(restricted)))
    print("PASS: merged Play package, minimum API 24, target API 36 and restricted permissions")

def fingerprint(text):
    marker = re.search(r"SHA256:\s*([A-Fa-f0-9:]{64,95})", text)
    if marker is None:
        raise ValueError("AAB upload certificate SHA256 missing")
    value = re.sub(r"[^A-Fa-f0-9]", "", marker.group(1)).upper()
    if len(value) != 64:
        raise ValueError("AAB upload certificate SHA256 invalid")
    return value


def check_archive(path):
    if not path.is_file() or path.stat().st_size < 500_000:
        raise ValueError("AAB missing or unexpectedly tiny")
    with zipfile.ZipFile(path) as archive:
        names = set(archive.namelist())
        for required in ("BundleConfig.pb", "base/manifest/AndroidManifest.xml",
                         "base/dex/classes.dex"):
            if required not in names:
                raise ValueError("Missing mandatory Android bundle entry: " + required)
        manifest = archive.read("base/manifest/AndroidManifest.xml")
        demo = demo_enabled()
        if (PLAY_REVIEW.encode("ascii") in manifest) != demo or (REVIEW_SAMPLE in names) != demo:
            raise ValueError("Packaged Play demo metadata or sample does not match the requested build mode")
        # Bundle manifests encode permission names as UTF-8 strings in protobuf.
        for permission in sorted(RESTRICTED_PERMISSIONS):
            if permission.encode("ascii") in manifest:
                raise ValueError("Restricted Play permission: " + permission)
        if not any(n.startswith("base/lib/arm64-v8a/") for n in names):
            raise ValueError("Play bundle missing ARM64 shared libraries")
        if not any(n.startswith("base/lib/armeabi-v7a/") for n in names):
            raise ValueError("Play bundle missing 32-bit ARM shared libraries")
        if any("twemoji" in n.lower() or "nabdh_emoji" in n.lower() for n in names):
            raise ValueError("Removed third-party emoji package is present in the AAB")
        rejected = archive.testzip()
        if rejected is not None:
            raise ValueError("AAB ZIP CRC verification failed: " + rejected)
    return True


def run(*args):
    completed = subprocess.run(args, capture_output=True, text=True, timeout=90)
    if completed.returncode:
        raise ValueError("Signed AAB verification command failed: " + args[0])
    return completed.stdout + "\n" + completed.stderr


def main():
    if len(sys.argv) == 3 and sys.argv[1] in ("--merged-manifest", "--direct-manifest"):
        try:
            path = Path(sys.argv[2])
            if sys.argv[1] == "--direct-manifest":
                direct = ET.parse(path).getroot()
                check_minimum_sdk(direct, 24)
                check_review_entry(direct, demo=False)
                check_scoped_media_permissions(direct)
                print("PASS: merged direct APK requires minimum API 24 and scoped photo/video access")
            else:
                check_merged_manifest(path)
        except (OSError, ValueError, ET.ParseError) as error:
            raise SystemExit("FAIL-CLOSED Play manifest: " + str(error))
        return
    if sys.argv[1:] == ["--self-test"]:
        assert fingerprint("SHA256: " + "AA:" * 31 + "AA") == "AA" * 32
        manifest = ET.fromstring(
            '<manifest xmlns:android="http://schemas.android.com/apk/res/android">'
            '<uses-sdk android:minSdkVersion="23"/></manifest>')
        check_minimum_sdk(manifest, 23)
        try:
            check_minimum_sdk(manifest, 24)
        except ValueError:
            pass
        else:
            raise AssertionError("Play API 23 manifest was accepted")
        manifest.find("uses-sdk").set(ANDROID + "minSdkVersion", "24")
        check_minimum_sdk(manifest, 24)
        ET.SubElement(manifest, "uses-permission", {
            ANDROID + "name": "android.permission.READ_EXTERNAL_STORAGE",
            ANDROID + "maxSdkVersion": "32",
        })
        check_scoped_media_permissions(manifest)
        for permission in PHOTO_VIDEO_PERMISSIONS:
            element = ET.SubElement(manifest, "uses-permission-sdk-23", {ANDROID + "name": permission})
            try:
                check_scoped_media_permissions(manifest)
            except ValueError:
                pass
            else:
                raise AssertionError("Broad gallery permission accepted: " + permission)
            manifest.remove(element)
        check_review_entry(manifest, demo=False)
        app = ET.SubElement(manifest, "application")
        ET.SubElement(app, "meta-data", {ANDROID + "name": PLAY_REVIEW, ANDROID + "value": "true"})
        check_review_entry(manifest, demo=True)
        try:
            check_review_entry(manifest, demo=False)
        except ValueError:
            pass
        else:
            raise AssertionError("Review mode was accepted in the direct APK")
        for text in ("no certificate", "SHA256: 1234"):
            try:
                fingerprint(text)
                raise AssertionError("Malformed certificate digest was accepted")
            except ValueError:
                pass
        print("PASS: Play AAB fingerprint, minimum API, and scoped photo/video permission guards")
        return
    if len(sys.argv) != 2:
        raise SystemExit("Usage: verify-release-aab.py signed.aab | {--merged-manifest,--direct-manifest} AndroidManifest.xml | --self-test")
    path = Path(sys.argv[1])
    expected = re.sub(r"[^A-Fa-f0-9]", "",
                      os.environ.get("NABDH_RELEASE_CERT_SHA256", "")).upper()
    if len(expected) != 64:
        raise SystemExit("Owner upload certificate secret missing")
    try:
        check_archive(path)
        result = run("jarsigner", "-verify", "-verbose", str(path))
        if "jar verified" not in result.lower():
            raise ValueError("AAB JAR signature did not verify")
        actual = fingerprint(run("keytool", "-J-Duser.language=en",
                                 "-printcert", "-jarfile", str(path)))
        if actual != expected:
            raise ValueError("Play upload AAB is signed by the wrong certificate")
    except (OSError, ValueError, zipfile.BadZipFile, subprocess.TimeoutExpired) as error:
        raise SystemExit("FAIL-CLOSED Play AAB: " + str(error))
    print("PASS: owner-signed Google Play upload AAB, verified certificate, "
          "ARM32/ARM64 and no removed emoji artwork")


if __name__ == "__main__":
    main()
