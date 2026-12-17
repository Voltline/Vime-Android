import base64
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import engine_release as release


class EncryptedArchiveTests(unittest.TestCase):
    def test_authenticated_open(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            key, plain, sealed, out = [root / n for n in ("key", "sample", "sealed", "opened")]
            plain.write_bytes(b"engine test fixture")
            key.write_bytes(base64.b64encode(os.urandom(32)))
            with patch.object(release, "KEY", key):
                release.crypt("seal", plain, sealed)
                release.crypt("open", sealed, out)
                self.assertEqual(out.read_bytes(), plain.read_bytes())
                damaged = bytearray(sealed.read_bytes())
                damaged[13] ^= 1
                (root / "damaged").write_bytes(damaged)
                with self.assertRaises(subprocess.CalledProcessError):
                    release.crypt("open", root / "damaged", root / "bad")
                self.assertFalse((root / "bad").exists())
                key.write_bytes(base64.b64encode(os.urandom(32)))
                with self.assertRaises(subprocess.CalledProcessError):
                    release.crypt("open", sealed, root / "wrong")
                self.assertFalse((root / "wrong").exists())

    def test_checksum_precedes_decryption(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "sample"
            path.write_bytes(b"invalid")
            with patch.object(release, "crypt") as crypt, self.assertRaises(SystemExit):
                release.unlock(path, path, {"sealed_sha256": "0" * 64})
            crypt.assert_not_called()
