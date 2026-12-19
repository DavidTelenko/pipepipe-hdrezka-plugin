#!/usr/bin/env bash
# Probes candidate mirrors and rewrites the "mirrors" list in config/remote-config.json with the
# ones that answer (an anti-bot challenge page counts as alive: the user can pass it in the web view).
# Usage: scripts/discover-mirrors.sh [extra-mirror ...]
set -euo pipefail
cd "$(dirname "$0")/.."
candidates=(https://rezka.ag https://rezka-ua.org https://hdrezka.me https://kinopub.me "$@")
alive=()
for m in "${candidates[@]}"; do
  code=$(curl -s -m 6 -o /tmp/mirror-probe.html -w '%{http_code}' -A 'Mozilla/5.0' "$m/" || true)
  if [[ "$code" =~ ^[1-4][0-9][0-9]$ ]] && { [[ "$code" != 403 ]] || grep -q 'within.website\|Just a moment' /tmp/mirror-probe.html; }; then
    alive+=("$m"); echo "alive  $m ($code)"
  else
    echo "dead   $m ($code)"
  fi
done
[[ ${#alive[@]} -gt 0 ]] || { echo "no mirror alive, leaving config untouched" >&2; exit 1; }
python3 - "${alive[@]}" <<'PY'
import json, sys
p = "config/remote-config.json"
c = json.load(open(p))
c["mirrors"] = sys.argv[1:]
json.dump(c, open(p, "w"), indent=2, ensure_ascii=False)
open(p, "a").write("\n")
PY
