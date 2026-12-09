#!/usr/bin/env bash
# Deploys the game's backend into the shared gopinath-apps project, touching only its own parts:
# the named Firestore database "onefinger", the "onefinger" functions codebase and the
# "onefinger-challenge" Hosting site. The (default) database, RTDB and other sites are not touched.
# Needs the Blaze plan on gopinath-apps.
set -euo pipefail
cd "$(dirname "$0")/.."
F="npx -y firebase-tools@latest"
P="--project gopinath-apps"

if ! $F firestore:databases:get onefinger $P >/dev/null 2>&1; then
  $F firestore:databases:create onefinger --location asia-south1 $P
fi
(cd functions && npm ci && npm run build && npm test)
$F deploy --only firestore,functions,hosting $P --non-interactive
