"""Run with python3 -m unittest discover -s scripts."""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from verify_engine import fingerprint


class EngineLockTests(unittest.TestCase):
    def setUp(self):
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.package = Path(scratch.name) / "Vime-Engine"
        self.core = self.package / "Sources/VimeCore"
        self.core.mkdir(parents=True)
        (self.package / "Package.swift").write_text("// fixture")
        (self.core / "Session.swift").write_text("struct Session {}")

    def test_checkout_metadata_and_local_builds_do_not_change_the_lock(self):
        original = fingerprint(self.package)
        (self.package / ".git").write_text("gitdir: /local/checkout")
        for directory in (".swiftpm", "Dependencies/VimeRime/.build", "Tests"):
            folder = self.package / directory
            folder.mkdir(parents=True)
            (folder / "temporary").write_text("local")
        self.assertEqual(fingerprint(self.package), original)

    def test_only_root_github_metadata_is_excluded(self):
        original = fingerprint(self.package)
        workflow = self.package / ".github/workflows/tests.yml"
        workflow.parent.mkdir(parents=True)
        workflow.write_text("name: Swift tests")
        self.assertEqual(fingerprint(self.package), original)
        nested = self.core / ".github/Input.swift"
        nested.parent.mkdir()
        nested.write_text("struct Input {}")
        self.assertNotEqual(fingerprint(self.package), original)

    def test_renames_edits_and_vendor_additions_change_the_lock(self):
        source = self.core / "Session.swift"
        initial = fingerprint(self.package)
        source.write_text("struct Session { var value: String }")
        edited = fingerprint(self.package)
        self.assertNotEqual(initial, edited)
        source.rename(self.core / "Input.swift")
        renamed = fingerprint(self.package)
        self.assertNotEqual(edited, renamed)
        header = self.package / "Dependencies/VimeRime/Bridge.h"
        header.parent.mkdir(parents=True)
        header.write_text("// C bridge")
        self.assertNotEqual(renamed, fingerprint(self.package))

    def test_unreviewed_checkout_fails_the_build_check(self):
        check = Path(__file__).with_name("verify_engine.py")
        result = subprocess.run([sys.executable, str(check)], capture_output=True, text=True,
                                env={**os.environ, "VIME_ENGINE_PATH": str(self.package)})
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("VimeEngine mismatch", result.stderr)
