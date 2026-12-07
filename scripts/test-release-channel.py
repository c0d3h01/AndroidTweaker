#!/usr/bin/env python3
"""Tests for release branch policy and the shared Android build sequence."""

import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

SCRIPT = Path(__file__).with_name("release-channel.py").resolve()


def release(version, code, beta=False, draft=False):
    return {
        "tag_name": f"v{version}",
        "prerelease": beta,
        "draft": draft,
        "assets": [{"name": f"androidtweaker-{version}-build.{code}.apk"}],
    }


class ReleaseChannelTest(unittest.TestCase):
    def resolve(self, branch, version, code, *published):
        with TemporaryDirectory() as folder:
            gradle = Path(folder, "app", "build.gradle.kts")
            gradle.parent.mkdir()
            gradle.write_text(f'versionName = "{version}"\nversionCode = {code}\n')
            return subprocess.run(
                [sys.executable, str(SCRIPT), branch, "--published"],
                cwd=folder,
                env={key: value for key, value in os.environ.items() if key != "GITHUB_OUTPUT"},
                input="\n".join(map(json.dumps, published)),
                capture_output=True,
                text=True,
            )

    def test_beta_only_publishes_from_beta(self):
        result = self.resolve("beta", "3.3.0-beta.2", 329, release("3.3.0-beta.1", 328, beta=True))
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("prerelease=true", result.stdout)
        self.assertIn("apk=androidtweaker-3.3.0-beta.2-build.329.apk", result.stdout)
        self.assertNotEqual(self.resolve("main", "3.3.0-beta.2", 329).returncode, 0)
        self.assertIn("skip=true", self.resolve("beta", "3.3.0", 330).stdout)

    def test_stable_promotion_requires_a_fresh_build_number(self):
        previous = release("3.3.0-beta.2", 329, beta=True)
        self.assertIn("exceed 329", self.resolve("main", "3.3.0", 329, previous).stderr)
        self.assertIn("skip=false", self.resolve("main", "3.3.0", 330, previous).stdout)

    def test_beta_cannot_publish_behind_stable(self):
        result = self.resolve("beta", "3.3.0-beta.4", 331, release("3.3.0", 330))
        self.assertIn("newer than v3.3.0", result.stderr)

    def test_published_version_is_immutable_and_drafts_are_explicit(self):
        self.assertIn("skip=true", self.resolve("main", "3.3.0", 330, release("3.3.0", 330)).stdout)
        self.assertIn("already has a draft", self.resolve("main", "3.3.0", 330, release("3.3.0", 330, draft=True)).stderr)

    def test_malformed_versions_are_rejected(self):
        self.assertNotEqual(self.resolve("beta", "3.3.0-beta.01", 330).returncode, 0)
        self.assertNotEqual(self.resolve("beta", "3.3.0-rc.1", 330).returncode, 0)


if __name__ == "__main__":
    unittest.main()
