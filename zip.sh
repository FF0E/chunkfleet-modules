#!/bin/bash
# Zips modules for the panel: every folder with a gamemode.toml, or only the ones named.
#   ./zip.sh            all of them, into zips/
#   ./zip.sh velocity   one of them
# The same files always make the same zip, so the panel recognises a module that has not changed.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p zips
for module in "${@:-*/}"; do
  for folder in $module; do
    name=${folder%/}
    [ -f "$name/gamemode.toml" ] || continue
    work=$(mktemp -d)
    cp -r "$name/." "$work"
    find "$work" -exec touch -d '2026-01-01 00:00:00 UTC' {} +
    rm -f "zips/$name.zip"
    (cd "$work" && find . -type f | LC_ALL=C sort | TZ=UTC zip -q -X -@ - ) > "zips/$name.zip"
    rm -r "$work"
    echo "zips/$name.zip"
  done
done
