"""Compare packaged engine files and host assets after an AAR build."""
import hashlib
import sys
from pathlib import Path
from zipfile import ZipFile

HOST = Path(__file__).resolve().parents[1] / "app/src/main/assets"


def verify(aar_path, apk_path):
    with ZipFile(aar_path) as aar, ZipFile(apk_path) as apk:
        expected = {name.replace("jni/", "lib/", 1): name for name in aar.namelist()
                    if name.startswith(("jni/", "assets/engine/")) and not name.endswith("/")}
        required = {"lib/arm64-v8a/libVimeEngine.so", "lib/arm64-v8a/libc++_shared.so",
                    "assets/engine/VERSION"}
        if not required.issubset(expected):
            raise ValueError("engine AAR incomplete")
        for name, source in expected.items():
            if hashlib.sha256(apk.read(name)).digest() != hashlib.sha256(aar.read(source)).digest():
                raise ValueError(f"engine file changed: {name}")
        host = [p for folder in ("privacy", "licenses") for p in (HOST / folder).rglob("*")
                if p.is_file() and not p.name.startswith(".")]
        for path in host:
            if apk.read("assets/" + path.relative_to(HOST).as_posix()) != path.read_bytes():
                raise ValueError(f"host asset changed: {path}")
        print(f"Verified {len(expected)} engine files and {len(host)} host assets")


if __name__ == "__main__":
    verify(*sys.argv[1:])
