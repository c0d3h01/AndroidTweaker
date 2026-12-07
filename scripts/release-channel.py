#!/usr/bin/env python3
"""Resolve app versions to GitHub release channels and validate published history."""

import argparse
import json
import os
from pathlib import Path
import re
import sys
from typing import NamedTuple

NUMBER = r"(?:0|[1-9][0-9]{0,8})"
VERSION = re.compile(rf"({NUMBER})\.({NUMBER})\.({NUMBER})(?:-beta\.([1-9][0-9]{{0,8}}))?")
BUILD_SUFFIX = re.compile(r"-build\.([1-9][0-9]*)\.apk$")
# v3.2.0 was the last release before we encoded Android build numbers in asset names.
LEGACY_VERSION_CODE = 320


class ReleaseVersion(NamedTuple):
    major: int
    minor: int
    patch: int
    stable: bool
    beta: int


def parse_version(name):
    match = VERSION.fullmatch(name)
    if not match:
        return None
    major, minor, patch, beta = match.groups()
    return ReleaseVersion(int(major), int(minor), int(patch), beta is None, int(beta or 0))


def read_build():
    source = Path("app/build.gradle.kts").read_text()
    name = re.search(r'^\s*versionName = "([^"]+)"$', source, re.MULTILINE)
    code = re.search(r"^\s*versionCode = ([0-9]+)$", source, re.MULTILINE)
    if not name or not code:
        raise ValueError("Set versionName and versionCode in app/build.gradle.kts.")
    version = name[1]
    parsed = parse_version(version)
    if not parsed or not 1 <= int(code[1]) <= 2_100_000_000:
        raise ValueError("Use X.Y.Z or X.Y.Z-beta.N and a valid Android versionCode.")
    return version, parsed, int(code[1])


def validate_history(version, parsed, code, releases):
    highest_code = LEGACY_VERSION_CODE
    for release in releases:
        tag = release["tag_name"]
        if tag == f"v{version}":
            if release["draft"]:
                raise ValueError(f"{tag} already has a draft release. Resolve it before publishing.")
            if release["prerelease"] != (not parsed.stable):
                raise ValueError(f"{tag} has the wrong GitHub prerelease flag.")
            return True
        if release["draft"]:
            continue
        for asset in release["assets"]:
            build = BUILD_SUFFIX.search(asset["name"])
            if build:
                highest_code = max(highest_code, int(build[1]))
    if code <= highest_code:
        raise ValueError(f"versionCode must exceed {highest_code}, the highest published build number.")

    for release in releases:
        if release["draft"] or (parsed.stable and release["prerelease"]):
            continue
        previous = parse_version(release["tag_name"].removeprefix("v"))
        if previous and release["prerelease"] == (not previous.stable) and previous >= parsed:
            raise ValueError(f"{version} must be newer than {release['tag_name']}.")
    return False


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("branch", choices=("main", "beta"))
    parser.add_argument("--published", action="store_true", help="Read published GitHub releases as JSON lines from stdin.")
    args = parser.parse_args()
    version, parsed, code = read_build()
    stable = parsed.stable
    if args.branch == "main" and not stable:
        raise ValueError("main publishes stable releases. Remove the beta suffix before promotion.")
    # Merging main back into beta can temporarily leave both branches on the same stable build.
    skip = args.branch == "beta" and stable
    if args.published and not skip:
        skip = validate_history(version, parsed, code, [json.loads(line) for line in sys.stdin if line.strip()])
    outputs = {
        "version": version,
        "code": code,
        "tag": f"v{version}",
        "prerelease": str(not stable).lower(),
        "skip": str(skip).lower(),
        "apk": f"androidtweaker-{version}-build.{code}.apk",
    }
    if target := os.environ.get("GITHUB_OUTPUT"):
        with open(target, "a") as file:
            file.writelines(f"{key}={value}\n" for key, value in outputs.items())
    else:
        print("\n".join(f"{key}={value}" for key, value in outputs.items()))


if __name__ == "__main__":
    try:
        main()
    except ValueError as error:
        sys.exit(str(error))
