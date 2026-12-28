#!/usr/bin/env python3
"""Report ELF symbol coverage for the actual APK or AAB, using only its entries."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from zipfile import ZipFile

LIBRARY = re.compile(r"(?:base/)?lib/([^/]+)/([^/]+\.so)")
METADATA = re.compile(
    r"BUNDLE-METADATA/com\.android\.tools\.build\.debugsymbols/([^/]+)/([^/]+\.so)\.(?:sym|dbg)"
)
MAPPING = "BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map"


def inspect(archive, name, temp):
    with archive.open(name) as source, temp.open("wb") as destination:
        while chunk := source.read(1024 * 1024):
            destination.write(chunk)
    if temp.stat().st_size == 0:
        raise ValueError(f"Empty ELF entry: {name}")
    result = subprocess.run(["readelf", "-n", "-SW", str(temp)],
                            check=True, capture_output=True, text=True)
    build_id = re.search(r"Build ID:\s*([a-fA-F0-9]+)", result.stdout)
    return (build_id.group(1).lower() if build_id else None,
            bool(re.search(r"\sSYMTAB\s", result.stdout)))


def datastore_prebuilts(dependencies):
    if dependencies is None:
        return {}
    versions = set(re.findall(
        r"androidx\.datastore:datastore-core-android:([0-9A-Za-z.\-]+)(?: -> ([0-9A-Za-z.\-]+))?",
        dependencies.read_text(encoding="utf-8")))
    resolved = {selected or requested for requested, selected in versions}
    if len(resolved) != 1:
        return {}
    version = resolved.pop()
    gradle = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    directory = gradle / "caches/modules-2/files-2.1/androidx.datastore/datastore-core-android" / version
    result = {}
    for aar in directory.glob(f"*/datastore-core-android-{version}.aar"):
        with ZipFile(aar) as source:
            for entry in source.namelist():
                match = re.fullmatch(r"jni/([^/]+)/libdatastore_shared_counter\.so", entry)
                if match:
                    digest = hashlib.sha256(source.read(entry)).hexdigest()
                    result.setdefault(match.group(1), set()).add(digest)
    return {abi: (version, hashes) for abi, hashes in result.items()}


def audit(path, dependencies=None):
    with path.open("rb") as file:
        print("Package SHA-256:", hashlib.file_digest(file, "sha256").hexdigest())
    vendor = datastore_prebuilts(dependencies)
    with ZipFile(path) as archive, tempfile.TemporaryDirectory() as directory:
        temp = Path(directory) / "library.elf"
        libs = {}
        symbols = {}
        for info in archive.infolist():
            lib, symbol = LIBRARY.fullmatch(info.filename), METADATA.fullmatch(info.filename)
            match = lib or symbol
            if not match:
                continue
            table = libs if lib else symbols
            key = match.groups()
            if key in table:
                raise ValueError(f"Duplicate native entry for {'/'.join(key)}")
            table[key] = info.filename
        if not libs:
            raise ValueError("No packaged libraries available to audit")
        if symbols.keys() - libs.keys():
            raise ValueError("Native symbol metadata has no corresponding packaged library")
        if path.suffix.lower() == ".aab":
            if MAPPING not in archive.namelist() or archive.getinfo(MAPPING).file_size == 0:
                raise ValueError("R8 mapping missing or empty in the AAB")
            print("R8 mapping bytes:", archive.getinfo(MAPPING).file_size)
        print("ABI/library | ELF build ID | Native symbol evidence")
        for key, library in sorted(libs.items()):
            build_id, embedded = inspect(archive, library, temp)
            if key in symbols:
                symbol_id, symbol_table = inspect(archive, symbols[key], temp)
                if not build_id or build_id != symbol_id or not symbol_table:
                    raise ValueError(f"Unverified native symbol metadata for {'/'.join(key)}")
                evidence = "packaged metadata verified by Build ID"
            elif embedded:
                evidence = "embedded symbol table"
            else:
                evidence = "stripped, no matching symbol data in this archive"
            abi, filename = key
            if filename == "libdatastore_shared_counter.so" and abi in vendor:
                version, hashes = vendor[abi]
                if hashlib.sha256(archive.read(library)).hexdigest() in hashes:
                    evidence += f" (byte-identical to androidx.datastore:datastore-core-android:{version})"
            print(f"{'/'.join(key)} | {build_id or 'unavailable'} | {evidence}")


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        raise SystemExit("Usage: audit-packaged-native-symbols.py APK_OR_AAB [RESOLVED_DEPENDENCIES]")
    try:
        audit(Path(sys.argv[1]), Path(sys.argv[2]) if len(sys.argv) == 3 else None)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Native symbol audit failed: {error}")
