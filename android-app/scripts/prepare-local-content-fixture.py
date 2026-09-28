#!/usr/bin/env python3
"""Build an explicitly debug-only HTTP manifest for emulator integration tests."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--pack", type=Path, required=True)
    parser.add_argument("--public-dir", type=Path, required=True)
    parser.add_argument("--base-url", required=True)
    args = parser.parse_args()

    raw = args.pack.read_bytes()
    pack = json.loads(raw)
    version = pack["contentVersion"]
    min_app_version = 2 if pack.get("schemaVersion") == 2 else 1
    digest = hashlib.sha256(raw).hexdigest()
    v1 = args.public_dir / "v1"
    packs = v1 / "packs"
    packs.mkdir(parents=True, exist_ok=True)
    (packs / f"{version}.json").write_bytes(raw)
    manifest = {
        "schemaVersion": 1,
        "contentVersion": version,
        "minAppVersion": min_app_version,
        "packUrl": f"{args.base_url.rstrip('/')}/v1/packs/{version}.json",
        "sha256": digest,
        "publishedAt": datetime.now(timezone.utc).isoformat(),
    }
    (v1 / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"prepared contentVersion={version} itemCount={len(pack['items'])} sha256={digest}")


if __name__ == "__main__":
    main()
