#!/bin/sh
# Pinned binary dependency; checksum verifies identity, not security or licensing.
set -eu
cd "$(dirname "$0")/.."
mkdir -p app/libs
asset=$(mktemp)
trap 'rm -f "$asset"' EXIT
curl -fL --retry 2 -o "$asset" https://raw.githubusercontent.com/AndreyPavlenko/Fermata/e9a0328a5200521802d734a098b8758a7b9ad784/fermata/lib/auto/aauto.aar
expected=99337c3b591ac9670c12b508da38886aedba61dd494f39f5f166f02580ec584b
actual=$(shasum -a 256 "$asset" | cut -d ' ' -f 1)
[ "$actual" = "$expected" ] || { echo "SDK checksum mismatch" >&2; exit 1; }
cp "$asset" app/libs/aauto.aar
