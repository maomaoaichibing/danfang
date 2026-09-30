# Calm Moment content service

This directory contains the small, read-only content service for the Android app. Run every command below from the repository root.

## Validate and publish

Validate the bundled v3 multimedia pack:

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli validate contracts/bundled/initial-pack.v3.json
```

Schema-v3 publication probes every referenced media URL, streams the bytes, checks MIME type, size, Range support and SHA-256, and refuses publication when any check fails. Therefore the placeholder URLs in the bundled review pack are valid for `validate` but intentionally cannot be published. Once a reviewed pack points at already-hosted immutable media, publish it with:

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli publish \
  contracts/bundled/initial-pack.v3.json \
  --releases-dir work/content-public/v1/packs \
  --public-dir work/content-public/v1 \
  --base-url https://content.example.com \
  --min-app-version 3 \
  --media-probe-timeout 10
```

Published content has this layout:

```text
work/content-public/
└── v1/
    ├── manifest.json
    └── packs/
        └── 2026.09.29.1.json
```

The manifest is replaced only after the immutable, version-named pack exists. `/v1/manifest.json` uses `Cache-Control: no-store`; versioned packs use `public, max-age=31536000, immutable`.

## Upload immutable media to Tencent COS

Install the optional COS adapter, then provide credentials and bucket identity through environment variables only:

```bash
python3.14 -m pip install -e 'content-service[cos]'
export TENCENT_SECRET_ID='...'
export TENCENT_SECRET_KEY='...'
export TENCENT_COS_BUCKET='bucket-appid'
export TENCENT_COS_REGION='ap-beijing'
```

Upload one reviewed asset. The command derives the object key from the file SHA-256, refuses an existing key with different metadata, uses an atomic create-if-absent request, and verifies the public URL before printing pack-ready JSON metadata:

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli upload-media \
  work/reviewed/impermanence.mp4 \
  --kind video \
  --prefix danfang/production \
  --public-base-url https://media.example.cn \
  --mime-type video/mp4
```

The CLI has no credential arguments and never prints credential values. A successful local fake-client test proves key construction, immutability behavior, and readback validation only; it does not prove the real bucket, permissions, domain, CDN, or public object access.

## Prepare an auditable CVM release

Turn an already-published local `v1` tree into an immutable release directory:

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli prepare-release \
  --public-root work/content-public \
  --release-root work/content-releases \
  --release-id 20261001T040000Z
```

Each bundle contains only the current manifest, its referenced pack, and `release.json` with content hashes, item count, build time, and media hosts. It contains no credentials or local absolute paths. Reusing a release ID with different bytes is rejected.

The files under `ops/content-platform/` are the production templates for Nginx, upload, atomic `current`/`previous` symlink switching, public digest and media-Range verification, rollback, and bounded log rotation. The deployment script requires these explicit variables at execution time:

```text
DANFANG_RELEASE_ID
DANFANG_SERVER
DANFANG_RELEASE_ROOT
DANFANG_PUBLIC_BASE_URL
DANFANG_BUNDLE_DIR
```

Preparing a bundle does not authorize or prove SSH upload, Nginx changes, DNS/TLS, public switching, or rollback. Bind those actions to the exact server, release ID, paths, and public URL immediately before execution.

## Serve and inspect locally

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli serve \
  --public-dir work/content-public \
  --host 127.0.0.1 \
  --port 8088
```

In a second terminal:

```bash
PYTHONPATH=content-service/src python3.14 -m calm_content.cli self-check http://127.0.0.1:8088
```

`/healthz` reports that the HTTP process is alive. `/readyz` additionally reloads and validates the referenced manifest and pack, so health can remain `200` while readiness is `503` when published content is missing or corrupt.

## Proof boundary

The test suite and local self-check prove the local contract, publication ordering, and HTTP behavior. Emulator integration is a separate rung. These checks do not prove cloud deployment, public reachability, physical-device acceptance, store review, or production publication.

For a repeatable v3 media fixture, emulator commands, cache reset boundary and manual checklist, see `docs/danfang-multimedia-local-acceptance.md`.
