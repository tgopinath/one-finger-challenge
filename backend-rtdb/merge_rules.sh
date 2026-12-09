#!/usr/bin/env bash
# Merges backend-rtdb/oneFinger.rules.json into the shared gopinath-apps RTDB rules.
# Only the "oneFinger" block is replaced; mactalk, neonStrike and the top level stay as they are.
set -euo pipefail
cd "$(dirname "$0")/.."
F="npx -y firebase-tools@latest"
I="--instance gopinath-apps-default-rtdb --project gopinath-apps"
TMP=$(mktemp -d)
$F database:get /.settings/rules $I > "$TMP/current.json"
python3 - "$TMP/current.json" backend-rtdb/oneFinger.rules.json "$TMP/merged.json" <<'PY'
import json, sys
cur = json.load(open(sys.argv[1])); block = json.load(open(sys.argv[2]))
before = {k: v for k, v in cur["rules"].items() if k != "oneFinger"}
cur["rules"]["oneFinger"] = block
after = {k: v for k, v in cur["rules"].items() if k != "oneFinger"}
assert before == after, "other blocks changed"
json.dump(cur, open(sys.argv[3], "w"), indent=2)
print("blocks:", list(cur["rules"].keys()))
PY
$F database:set /.settings/rules "$TMP/merged.json" $I --force
