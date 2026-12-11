#!/bin/bash
# Copies VimeRime (librime + deps) from the Vime checkout next to this repo into
# vendor/VimeRime and applies the fixes Android needs. Vime keeps only the Boost
# headers Apple targets reach, and LevelDB's config assumes Apple.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
dest=$root/vendor/VimeRime
mkdir -p "$dest"
rsync -a --delete --exclude .build --exclude Tests --exclude Schema "$vime/Dependencies/VimeRime/" "$dest/"
sed -i '' '/testTarget/d' "$dest/Package.swift"
boost=$dest/Sources/CRime/vendor/boost/boost/config/platform
mkdir -p "$boost"
curl -fsSL -o "$boost/linux.hpp" https://raw.githubusercontent.com/boostorg/config/boost-1.90.0/include/boost/config/platform/linux.hpp
python3 - "$dest/Sources/CRime/vendor/leveldb/port/port_config.h" <<'PY'
import sys
p = sys.argv[1]; s = open(p).read()
old = '#define HAVE_FDATASYNC 0\n#define HAVE_FULLFSYNC 1\n'
new = '#if defined(__APPLE__)\n#define HAVE_FDATASYNC 0\n#define HAVE_FULLFSYNC 1\n#else\n#define HAVE_FDATASYNC 1\n#define HAVE_FULLFSYNC 0\n#endif\n'
if old in s: open(p, 'w').write(s.replace(old, new))
PY
echo "vendor/VimeRime synced from $vime ($(git -C "$vime" rev-parse --short HEAD))"
