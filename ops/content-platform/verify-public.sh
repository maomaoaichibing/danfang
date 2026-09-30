#!/usr/bin/env bash
set -euo pipefail

: "${DANFANG_PUBLIC_BASE_URL:?DANFANG_PUBLIC_BASE_URL is required}"

base_url="${DANFANG_PUBLIC_BASE_URL%/}"
case "$base_url" in
  https://*) ;;
  *) echo "DANFANG_PUBLIC_BASE_URL must use HTTPS" >&2; exit 2 ;;
esac

verify_tmp="$(mktemp -d)"
trap 'rm -rf "$verify_tmp"' EXIT

curl --fail --silent --show-error "$base_url/healthz" >"$verify_tmp/health.json"
curl --fail --silent --show-error "$base_url/readyz" >"$verify_tmp/ready.json"
curl --fail --silent --show-error "$base_url/v1/manifest.json" >"$verify_tmp/manifest.json"

content_version="$(python3 - "$verify_tmp/manifest.json" <<'PY'
import json, pathlib, sys
payload = json.loads(pathlib.Path(sys.argv[1]).read_text())
version = payload.get("contentVersion")
if not isinstance(version, str) or not version:
    raise SystemExit("manifest contentVersion missing")
print(version)
PY
)"
curl --fail --silent --show-error \
  "$base_url/v1/packs/$content_version.json" >"$verify_tmp/pack.json"

python3 - "$verify_tmp/manifest.json" "$verify_tmp/pack.json" "$verify_tmp/media-urls.txt" <<'PY'
import hashlib, json, pathlib, sys
manifest_path, pack_path, media_path = map(pathlib.Path, sys.argv[1:])
manifest = json.loads(manifest_path.read_text())
raw = pack_path.read_bytes()
if hashlib.sha256(raw).hexdigest() != manifest.get("sha256"):
    raise SystemExit("public pack digest mismatch")
pack = json.loads(raw)
urls = []
for item in pack.get("items", []):
    media = item.get("content", {}).get("media")
    if isinstance(media, dict) and isinstance(media.get("mediaUrl"), str):
        urls.append(media["mediaUrl"])
media_path.write_text("".join(f"{url}\n" for url in sorted(set(urls))))
PY

while IFS= read -r media_url; do
  [ -n "$media_url" ] || continue
  curl --fail --silent --show-error --range 0-0 \
    --dump-header "$verify_tmp/range.headers" --output "$verify_tmp/range.byte" "$media_url"
  grep -Eiq '^HTTP/[^ ]+ 206' "$verify_tmp/range.headers"
  grep -Eiq '^accept-ranges:[[:space:]]*bytes' "$verify_tmp/range.headers"
done <"$verify_tmp/media-urls.txt"

echo "public verification passed contentVersion=$content_version"
