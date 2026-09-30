#!/usr/bin/env bash
set -euo pipefail

: "${DANFANG_RELEASE_ID:?DANFANG_RELEASE_ID is required}"
: "${DANFANG_SERVER:?DANFANG_SERVER is required}"
: "${DANFANG_RELEASE_ROOT:?DANFANG_RELEASE_ROOT is required}"
: "${DANFANG_PUBLIC_BASE_URL:?DANFANG_PUBLIC_BASE_URL is required}"

ssh "$DANFANG_SERVER" bash -s -- "$DANFANG_RELEASE_ROOT" "$DANFANG_RELEASE_ID" <<'REMOTE'
set -euo pipefail
root="$1"
expected="$2"
current_id="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["releaseId"])' "$root/current/release.json")"
test "$current_id" = "$expected"
test -L "$root/previous"
current_target="$(readlink -f "$root/current")"
previous_target="$(readlink -f "$root/previous")"
ln -s "$previous_target" "$root/.current.rollback"
mv -Tf "$root/.current.rollback" "$root/current"
ln -s "$current_target" "$root/.previous.rollback"
mv -Tf "$root/.previous.rollback" "$root/previous"
REMOTE

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if ! DANFANG_PUBLIC_BASE_URL="$DANFANG_PUBLIC_BASE_URL" "$script_dir/verify-public.sh"; then
  echo "rollback target failed public verification; inspect current and previous immediately" >&2
  exit 1
fi
echo "rollback complete from releaseId=$DANFANG_RELEASE_ID"
