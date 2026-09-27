# Calm Moment content service

This directory contains the small, read-only content service for the Android app. Run every command below from the repository root.

## Validate and publish

Validate the canonical launch pack:

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli validate contracts/bundled/initial-pack.v1.json
```

Publish it into a local public tree:

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli publish \
  contracts/bundled/initial-pack.v1.json \
  --releases-dir work/content-public/v1/packs \
  --public-dir work/content-public/v1 \
  --base-url https://content.example.com \
  --min-app-version 1
```

Published content has this layout:

```text
work/content-public/
└── v1/
    ├── manifest.json
    └── packs/
        └── 2026.09.27.1.json
```

The manifest is replaced only after the immutable, version-named pack exists. `/v1/manifest.json` uses `Cache-Control: no-store`; versioned packs use `public, max-age=31536000, immutable`.

## Serve and inspect locally

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli serve \
  --public-dir work/content-public \
  --host 127.0.0.1 \
  --port 8088
```

In a second terminal:

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli self-check http://127.0.0.1:8088
```

`/healthz` reports that the HTTP process is alive. `/readyz` additionally reloads and validates the referenced manifest and pack, so health can remain `200` while readiness is `503` when published content is missing or corrupt.

## Proof boundary

The test suite and local self-check prove the local contract, publication ordering, and HTTP behavior. They do not prove a cloud deployment, public reachability, Android integration, domain-expert editorial acceptance, store review, or publication.
