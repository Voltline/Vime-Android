#!/usr/bin/env python3
"""Build a self-contained arm64 engine AAR from the locked sources."""
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]


def pack(stage, output):
    assets = stage / "assets/engine"
    libs = stage / "jniLibs/arm64-v8a"
    digest = (ROOT / "engine/VimeEngine.sha256").read_text().strip()
    if not (assets / "VERSION").read_text().startswith(digest[:12] + "-"):
        raise ValueError("stale engine assets")
    for path in [libs / "libVimeEngine.so", libs / "libc++_shared.so",
                 assets / "KanaReading.bin", assets / "VimeChineseTokenizerV1.model",
                 assets / "VimeJapaneseTokenizerV6.model",
                 assets / "TinyChineseV3KVBatchV5FP32KVINT8.mlmodelc/model.vimeml",
                 assets / "TinyJapaneseV7M8D384S1KVBatchV5FP32KVINT8.mlmodelc/model.vimeml"]:
        if not path.is_file() or not path.stat().st_size:
            raise ValueError(f"missing engine input: {path}")
    if not any((assets / "RimeData.bundle").rglob("*.table.bin")):
        raise ValueError("missing Rime tables")
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED, compresslevel=3) as aar:
        aar.writestr("AndroidManifest.xml", '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.voltline.vime.engine"><uses-sdk android:minSdkVersion="28"/></manifest>')
        aar.writestr("META-INF/vime-engine.sha256", digest + "\n")
        for base, prefix in [(libs, "jni/arm64-v8a"), (assets, "assets/engine")]:
            for path in sorted(base.rglob("*")):
                if path.is_file() and not path.name.startswith("."):
                    aar.write(path, f"{prefix}/{path.relative_to(base)}")


def main():
    dist = ROOT / "build/engine"
    dist.mkdir(parents=True, exist_ok=True)
    revision = (ROOT / "engine/VimeEngine.revision").read_text().strip()
    with tempfile.TemporaryDirectory(dir=dist) as temp:
        stage = Path(temp)
        for script in ["build_engine.sh", "sync_assets.sh"]:
            subprocess.run([ROOT / "scripts" / script], check=True,
                           env=dict(os.environ, VIME_AAR_STAGE=temp))
        archive = stage / f"VimeEngine-{revision}.aar"
        pack(stage, archive)
        checksum = hashlib.sha256(archive.read_bytes()).hexdigest()
        target = archive.replace(dist / archive.name)
        print(f"{checksum}  {target}")


if __name__ == "__main__":
    main()
