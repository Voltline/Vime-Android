#!/usr/bin/env python3
"""Build, publish or fetch the encrypted Android engine. Run from any directory."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "build/engine"
LOCK = ROOT / "engine/AndroidRelease.json"
REPO = "Voltline/Vime-Engine"
KEY = Path(os.environ.get("VIME_AAR_KEY_FILE", "~/.config/vime/engine-android.key")).expanduser().resolve()


def run(*cmd):
    subprocess.run(cmd, cwd=ROOT, check=True)


def sha(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def crypt(mode, src, dst):
    java = Path(os.environ["JAVA_HOME"]) / "bin/java" if "JAVA_HOME" in os.environ else "java"
    run(java, "-Xmx1g", "scripts/EngineSeal.java", mode, KEY, src, dst)


def version():
    rev = (ROOT / "engine/VimeEngine.revision").read_text().strip()
    digest = (ROOT / "engine/VimeEngine.sha256").read_text().strip()
    require(re.fullmatch("[0-9a-f]{40}", rev) and re.fullmatch("[0-9a-f]{64}", digest), "Invalid engine pin")
    return rev, digest


def verify(path, lock):
    require(sha(path) == lock["aar_sha256"], "AAR checksum mismatch")
    with ZipFile(path) as aar:
        require(aar.read("META-INF/vime-engine.sha256").decode().strip() == lock["source_sha256"],
                "Unexpected engine fingerprint")
        require(aar.read("assets/engine/VERSION").decode().strip() == lock["resources"], "Wrong assets")


def unlock(src, dst, lock):
    require(sha(src) == lock["sealed_sha256"], "Encrypted file checksum mismatch")
    crypt("open", src, dst)
    verify(dst, lock)


def bridge():
    # Changes to JNI, the Swift client manifest, or packaging require a new release.
    files = ["engine/Package.swift", "engine/Package.resolved", "engine/Sources",
             "scripts/build_engine.sh", "scripts/sync_assets.sh", "scripts/package_engine.py",
             "scripts/build_kana_index.py", "scripts/convert_vimeml.py"]
    result = hashlib.sha256()
    for name in files:
        path = ROOT / name
        inputs = sorted(path.rglob("*")) if path.is_dir() else [path]
        for item in inputs:
            if item.is_file() and not item.name.startswith("."):
                result.update(item.relative_to(ROOT).as_posix().encode() + b"\0")
                result.update(bytes.fromhex(sha(item)))
    return result.hexdigest()


def prepare(tmp):
    rev, digest = version()
    require(not subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT),
            "Commit build inputs before preparing a release")
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    engine = Path(os.environ.get("VIME_ENGINE_PATH", ROOT.parent / "Vime-Engine"))
    require(subprocess.check_output(["git", "-C", engine, "rev-parse", rev], text=True).strip() == rev,
            "Missing engine revision")
    run(sys.executable, "scripts/package_engine.py")
    aar = DIST / f"VimeEngine-{rev}.aar"
    run("./gradlew", f"-PvimeEngineAar={aar}", ":app:assembleDebug", ":app:testDebugUnitTest")
    run(sys.executable, "scripts/verify_aar_apk.py", aar, "app/build/outputs/apk/debug/app-debug.apk")
    sealed = tmp / (aar.name + ".gcm")
    crypt("seal", aar, sealed)
    with ZipFile(aar) as archive:
        resources = archive.read("assets/engine/VERSION").decode().strip()
    lock = dict(format=1, engine=rev, source_sha256=digest, android=commit,
                bridge_sha256=bridge(), resources=resources,
                aar_sha256=sha(aar), sealed_sha256=sha(sealed))
    unlock(sealed, tmp / "verified.aar", lock)
    sealed.replace(DIST / sealed.name)
    (tmp / LOCK.name).write_text(json.dumps(lock, indent=2) + "\n")
    (tmp / LOCK.name).replace(LOCK)
    print("Prepared", LOCK)


def transfer(action, tmp):
    lock = json.loads(LOCK.read_text())
    rev, digest = version()
    require(lock["format"] == 1 and (lock["engine"], lock["source_sha256"]) == (rev, digest),
            "Restore AndroidRelease.json with both engine pins")
    require(re.fullmatch("[0-9a-f]{64}", lock["sealed_sha256"]), "Invalid encrypted digest")
    tag = f"android-engine-{rev[:12]}-{lock['sealed_sha256'][:12]}"
    name = f"VimeEngine-{rev}.aar.gcm"
    require(bridge() == lock["bridge_sha256"], "Bridge changed")
    if action == "publish":
        src = DIST / name
        unlock(src, tmp / "verified.aar", lock)
        require(not subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT),
                "Commit the reviewed release lock before publishing")
        notes = (f"Android arm64-v8a · API 28+ · AES-256-GCM\n\n"
                 f"Engine `{rev}`\n\nAndroid build `{lock['android']}`\n\n"
                 f"Encrypted SHA-256 `{lock['sealed_sha256']}`\n\n"
                 "Authorized developers can run `python3 scripts/engine_release.py fetch` "
                 "in the matching Vime-Android checkout.")
        run("gh", "release", "create", tag, src, LOCK, "--repo", REPO, "--target", rev,
            "--prerelease", "--latest=false", "--title", f"Vime Engine · Android {rev[:12]}", "--notes", notes)
    else:
        run("gh", "release", "download", tag, "--repo", REPO, "--pattern", name, "--dir", tmp)
        out = tmp / name[:-4]
        unlock(tmp / name, out, lock)
        cache = ROOT / "vendor/engine"
        cache.mkdir(parents=True, exist_ok=True)
        print(out.replace(cache / out.name))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["keygen", "prepare", "publish", "fetch"])
    args = parser.parse_args()
    os.umask(0o077)
    if args.action == "keygen":
        require(ROOT not in KEY.parents, "Keep the key outside the checkout")
        KEY.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
        with KEY.open("xb") as f:
            f.write(base64.b64encode(secrets.token_bytes(32)) + b"\n")
        print("Back up this private key securely:", KEY)
        return
    require(KEY.is_file(), f"Missing authorized key at {KEY}")
    DIST.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=DIST) as folder:
        if args.action == "prepare":
            prepare(Path(folder))
        else:
            transfer(args.action, Path(folder))


if __name__ == "__main__":
    main()
