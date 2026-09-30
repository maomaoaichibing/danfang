#!/usr/bin/env bash
set -euo pipefail

: "${DANFANG_RELEASE_ID:?DANFANG_RELEASE_ID is required}"
: "${DANFANG_SERVER:?DANFANG_SERVER is required}"
: "${DANFANG_RELEASE_ROOT:?DANFANG_RELEASE_ROOT is required}"
: "${DANFANG_PUBLIC_BASE_URL:?DANFANG_PUBLIC_BASE_URL is required}"
: "${DANFANG_BUNDLE_DIR:?DANFANG_BUNDLE_DIR is required}"

case "$DANFANG_RELEASE_ID" in
  *[!A-Za-z0-9._-]*|'') echo "invalid DANFANG_RELEASE_ID" >&2; exit 2 ;;
esac
case "$DANFANG_SERVER$DANFANG_RELEASE_ROOT" in
  *[[:space:]]*) echo "server and release root must not contain whitespace" >&2; exit 2 ;;
esac

bundle_dir="${DANFANG_BUNDLE_DIR%/}"
python3 - "$bundle_dir/release.json" "$DANFANG_RELEASE_ID" <<'PY'
import json, pathlib, sys
path, expected = pathlib.Path(sys.argv[1]), sys.argv[2]
payload = json.loads(path.read_text())
if payload.get("releaseId") != expected:
    raise SystemExit("bundle releaseId does not match DANFANG_RELEASE_ID")
PY

incoming="$DANFANG_RELEASE_ROOT/releases/.incoming-$DANFANG_RELEASE_ID"
ssh "$DANFANG_SERVER" bash -s -- "$incoming" <<'REMOTE'
set -euo pipefail
incoming="$1"
test ! -e "$incoming"
mkdir -p "$(dirname "$incoming")"
REMOTE
scp -r "$bundle_dir" "$DANFANG_SERVER:$incoming"

ssh "$DANFANG_SERVER" bash -s -- \
  "$DANFANG_RELEASE_ROOT" "$DANFANG_RELEASE_ID" "$incoming" <<'REMOTE'
set -euo pipefail
root="$1"
release_id="$2"
incoming="$3"
candidate="$root/releases/$release_id"
python3 - "$incoming/release.json" "$release_id" <<'PY'
import hashlib, json, pathlib, sys
metadata_path, expected = pathlib.Path(sys.argv[1]), sys.argv[2]
metadata = json.loads(metadata_path.read_text())
if metadata.get("releaseId") != expected:
    raise SystemExit("server bundle releaseId mismatch")
manifest_path = metadata_path.parent / "public/v1/manifest.json"
manifest = json.loads(manifest_path.read_text())
pack_path = metadata_path.parent / "public/v1/packs" / f"{manifest['contentVersion']}.json"
if hashlib.sha256(manifest_path.read_bytes()).hexdigest() != metadata.get("manifestSha256"):
    raise SystemExit("server manifest digest mismatch")
if hashlib.sha256(pack_path.read_bytes()).hexdigest() != metadata.get("packSha256"):
    raise SystemExit("server pack digest mismatch")
PY
if [ -e "$candidate" ]; then
  diff -qr "$incoming" "$candidate" >/dev/null
  rm -rf "$incoming"
else
  mv "$incoming" "$candidate"
fi
if [ -L "$root/current" ]; then
  prior="$(readlink -f "$root/current")"
  ln -s "$prior" "$root/.previous.next"
  mv -Tf "$root/.previous.next" "$root/previous"
fi
ln -s "$candidate" "$root/.current.next"
mv -Tf "$root/.current.next" "$root/current"
test "$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["releaseId"])' "$root/current/release.json")" = "$release_id"
REMOTE

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if ! DANFANG_PUBLIC_BASE_URL="$DANFANG_PUBLIC_BASE_URL" "$script_dir/verify-public.sh"; then
  ssh "$DANFANG_SERVER" bash -s -- "$DANFANG_RELEASE_ROOT" <<'REMOTE'
set -euo pipefail
root="$1"
test -L "$root/previous"
prior="$(readlink -f "$root/previous")"
ln -s "$prior" "$root/.current.rollback"
mv -Tf "$root/.current.rollback" "$root/current"
REMOTE
  echo "public verification failed; previous release restored" >&2
  exit 1
fi

echo "deployed releaseId=$DANFANG_RELEASE_ID"
echo "rollback: DANFANG_RELEASE_ID=$DANFANG_RELEASE_ID DANFANG_SERVER=$DANFANG_SERVER DANFANG_RELEASE_ROOT=$DANFANG_RELEASE_ROOT DANFANG_PUBLIC_BASE_URL=$DANFANG_PUBLIC_BASE_URL $script_dir/rollback-release.sh"
