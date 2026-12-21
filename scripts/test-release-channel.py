#!/usr/bin/env python3
"""Tests for the release version policy."""

import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

SCRIPT = Path(__file__).with_name("release-channel.py").resolve()


def release(version, code, prerelease=False, draft=False):
    return {
        "tag_name": f"v{version}",
        "prerelease": prerelease,
        "draft": draft,
        "assets": [{"name": f"androidtweaker-{version}-build.{code}.apk"}],
    }


class ReleaseChannelTest(unittest.TestCase):
    def resolve(self, version, code, *published):
        with TemporaryDirectory() as folder:
            gradle = Path(folder, "app", "build.gradle.kts")
            gradle.parent.mkdir()
            gradle.write_text(f'versionName = "{version}"\nversionCode = {code}\n')
            return subprocess.run(
                [sys.executable, str(SCRIPT), "--published"],
                cwd=folder,
                env={key: value for key, value in os.environ.items() if key != "GITHUB_OUTPUT"},
                input="\n".join(map(json.dumps, published)),
                capture_output=True,
                text=True,
            )

    def test_stable_release_outputs(self):
        result = self.resolve("3.5.0", 345, release("3.4.3", 344))
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("tag=v3.5.0", result.stdout)
        self.assertIn("skip=false", result.stdout)
        self.assertIn("apk=androidtweaker-3.5.0-build.345.apk", result.stdout)

    def test_old_beta_build_numbers_still_count(self):
        previous = release("3.4.2-beta.1", 342, prerelease=True)
        self.assertIn("exceed 342", self.resolve("3.4.2", 342, previous).stderr)
        self.assertIn("skip=false", self.resolve("3.4.2", 343, previous).stdout)

    def test_cannot_publish_behind_stable(self):
        self.assertIn("newer than v3.4.3", self.resolve("3.4.1", 345, release("3.4.3", 344)).stderr)

    def test_published_version_is_immutable_and_drafts_are_explicit(self):
        self.assertIn("skip=true", self.resolve("3.3.0", 330, release("3.3.0", 330)).stdout)
        self.assertIn("already has a draft", self.resolve("3.3.0", 330, release("3.3.0", 330, draft=True)).stderr)
        self.assertIn("marked as a prerelease", self.resolve("3.3.0", 330, release("3.3.0", 330, prerelease=True)).stderr)

    def test_prerelease_and_malformed_versions_are_rejected(self):
        for version in ("3.3.0-beta.1", "3.3.0-rc.1", "3.3"):
            self.assertNotEqual(self.resolve(version, 330).returncode, 0, version)


if __name__ == "__main__":
    unittest.main()
