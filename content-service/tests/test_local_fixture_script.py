from __future__ import annotations

import json
from pathlib import Path
import subprocess
import sys


REPO_ROOT = Path(__file__).resolve().parents[2]
SCRIPT = REPO_ROOT / "android-app" / "scripts" / "prepare-local-content-fixture.py"
V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"


def test_local_fixture_uses_schema_compatible_minimum_app_version(tmp_path: Path) -> None:
    public_dir = tmp_path / "public"

    subprocess.run(
        [
            sys.executable,
            str(SCRIPT),
            "--pack",
            str(V2_PACK),
            "--public-dir",
            str(public_dir),
            "--base-url",
            "http://10.0.2.2:18088",
        ],
        check=True,
        capture_output=True,
        text=True,
    )

    manifest = json.loads((public_dir / "v1" / "manifest.json").read_bytes())
    assert manifest["contentVersion"] == "2026.09.28.1"
    assert manifest["minAppVersion"] == 2
