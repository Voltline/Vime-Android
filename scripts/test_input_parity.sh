#!/bin/bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
./gradlew :app:testDebugUnitTest --tests com.voltline.vime.InputParityTest "$@"
