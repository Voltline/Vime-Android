#!/usr/bin/env python3
"""Check the build inputs even when VIME_ENGINE_PATH points at an unpacked source archive."""
import argparse
import hashlib
import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / "engine" / "VimeEngine.sha256"


def fingerprint(engine):
    if not (engine / "Sources/VimeCore").is_dir():
        raise SystemExit(f"No VimeCore at {engine}. Set VIME_ENGINE_PATH to the Swift package directory.")
    digest = hashlib.sha256()
    for directory, children, files in os.walk(engine, onerror=raise_error):
        children[:] = sorted(name for name in children if name not in {".build", ".git", ".swiftpm", "Tests"})
        if Path(directory) == engine and ".github" in children:
            children.remove(".github")
        for name in sorted(files):
            path = Path(directory) / name
            if name in {".DS_Store", ".git", ".gitignore", "Package.resolved"} or path.suffix == ".md":
                continue
            digest.update(path.relative_to(engine).as_posix().encode() + b"\0")
            digest.update(hashlib.sha256(path.read_bytes()).digest())
    return digest.hexdigest()


def raise_error(error):
    raise error


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--update", action="store_true", help="record a reviewed engine revision")
    args = parser.parse_args()
    vime = Path(os.environ.get("VIME", ROOT.parent / "Vime"))
    engine = Path(os.environ.get("VIME_ENGINE_PATH", vime / "Packages/VimeEngine")).resolve()
    actual = fingerprint(engine)
    if args.update:
        LOCK.write_text(actual + "\n", encoding="ascii")
    elif LOCK.read_text(encoding="ascii").strip() != actual:
        raise SystemExit(f"VimeEngine mismatch at {engine} ({actual}). Check the checkout before updating {LOCK}.")
    print(f"Verified VimeEngine {actual}")


if __name__ == "__main__":
    main()
