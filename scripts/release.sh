#!/usr/bin/env bash
# Builds, signs and publishes the plugin as a GitHub release whose assets are index.json + the .ppp.
# Needs ANDROID_HOME (env or .env), gh (logged in) and signing.key (create once with ./gradlew :tools:genKey, back it up).
# Usage: scripts/release.sh
set -euo pipefail
cd "$(dirname "$0")/.."
[[ -f .env ]] && { set -a; source .env; set +a; }
[[ -f signing.key ]] || { echo "signing.key missing: run ./gradlew :tools:genKey" >&2; exit 1; }
version=$(python3 -c "import json;print(json.load(open('src/main/resources/plugin.json'))['versionName'])")
rm -rf build/repo
./gradlew test :tools:index
gh release create "v$version" build/repo/*.ppp build/repo/index.json \
  --title "HDRezka plugin $version" --notes "Add this repository URL in PipePipe: https://github.com/$(gh repo view --json nameWithOwner -q .nameWithOwner)/releases/latest/download/index.json"
