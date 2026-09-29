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
