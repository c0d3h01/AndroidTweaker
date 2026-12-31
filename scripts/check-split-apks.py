#!/usr/bin/env python3
"""Checks that the APKs for one processor type hold the same app as the universal one, which is reviewed and committed.

Prints the ABI of each. Usage: scripts/check-split-apks.py [folder]   (default: app/release)
"""

from pathlib import Path
import sys
from zipfile import ZipFile

ABIS = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")


def content(apk):
    """Every file by its checksum, without the signature, which differs for each APK."""
    with ZipFile(apk) as zipped:
        return {file.filename: file.CRC for file in zipped.infolist() if not file.filename.startswith("META-INF/")}


def main(folder):
    universal = content(folder / "androidtweaker.apk")
    for abi in ABIS:
        apk = folder / f"androidtweaker-{abi}.apk"
        if not apk.is_file():
            sys.exit(f"{apk} is missing. Run make release.")
        libraries = f"lib/{abi}/"
        expected = {name: crc for name, crc in universal.items() if not name.startswith("lib/") or name.startswith(libraries)}
        if not any(name.startswith(libraries) for name in expected):
            sys.exit(f"The universal APK has nothing for {abi}.")
        found = content(apk)
        if found != expected:
            wrong = sorted(name for name in found.keys() | expected.keys() if found.get(name) != expected.get(name))
            sys.exit(f"{apk} differs from the universal APK: {', '.join(wrong[:5])}. Run make release and commit the APK.")
        print(abi)


if __name__ == "__main__":
    main(Path(sys.argv[1] if len(sys.argv) > 1 else "app/release"))
