#!/bin/bash
# Waits for the GitHub Actions run of a commit and prints "<status> <conclusion> <run id> #<run number>".
#   tools/ci/waitci.sh <sha> [workflow name, default: build]     (use "inspect" for the ci-inspect branch)
# Only push runs count (a pull request from this branch shows up as a skipped run). Polls the public API every 20 s
# for up to 40 min. Run it in the background (it sleeps), e.g. with the Bash tool's run_in_background, and read the
# result when it exits. Unauthenticated: 60 API calls per hour.
# the API's head_sha filter matches only full hashes: a short one is expanded here
sha=$(git rev-parse --verify --quiet "$1^{commit}" 2>/dev/null || echo "$1")
name=${2:-build}
for i in $(seq 1 120); do
  out=$(curl -s "https://api.github.com/repos/rhijnvanderweel-art/Avatar-bending-mod/actions/runs?head_sha=$sha" | python3 -c "
import json,sys
d=json.load(sys.stdin)
r=[x for x in d.get('workflow_runs',[]) if x['name']=='$name' and x['event']=='push']
if r: x=r[0]; print(x['status'], x['conclusion'], x['id'], '#'+str(x['run_number']))
")
  if [[ "$out" == completed* ]]; then echo "$out"; exit 0; fi
  sleep 20
done
echo timeout
