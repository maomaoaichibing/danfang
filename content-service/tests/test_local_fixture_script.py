from __future__ import annotations

import hashlib
import json
from pathlib import Path
import subprocess
import sys


REPO_ROOT = Path(__file__).resolve().parents[2]
SCRIPT = REPO_ROOT / "android-app" / "scripts" / "prepare-local-content-fixture.py"
V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"
V3_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"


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
    assert manifest["contentVersion"] == "2026.10.02.1"
    assert manifest["minAppVersion"] == 2


def test_local_fixture_generates_playable_v3_media_and_real_digests(tmp_path: Path) -> None:
    public_dir = tmp_path / "public"

    subprocess.run(
        [
            sys.executable,
            str(SCRIPT),
            "--pack",
            str(V3_PACK),
            "--public-dir",
            str(public_dir),
            "--base-url",
            "http://10.0.2.2:18088",
            "--content-version",
            "2026.09.29.99",
        ],
        check=True,
        capture_output=True,
        text=True,
    )

    manifest = json.loads((public_dir / "v1" / "manifest.json").read_bytes())
    assert manifest["contentVersion"] == "2026.09.29.99"
    pack = json.loads((public_dir / "v1" / "packs" / "2026.09.29.99.json").read_bytes())
    assert pack["contentVersion"] == "2026.09.29.99"
    assert pack["packId"].endswith("-local-2026.09.29.99")
    media_dir = public_dir / "media"
    assert manifest["minAppVersion"] == 3
    media_files = {path for path in media_dir.rglob("*") if path.is_file()}
    assert {(path.parent.name, path.suffix) for path in media_files} == {
        ("video", ".mp4"),
        ("audio", ".m4a"),
        ("image", ".webp"),
        ("subtitle", ".vtt"),
    }
    assert all(path.stem == hashlib.sha256(path.read_bytes()).hexdigest() for path in media_files)
    for item in pack["items"]:
        if item["format"] not in {"video", "audio"}:
            continue
        media = item["content"]["media"]
        media_url_prefix = "http://10.0.2.2:18088/media/"
        assert media["mediaUrl"].startswith(media_url_prefix)
        media_path = media_dir / media["mediaUrl"].removeprefix(media_url_prefix)

        assert media_path.parent.name == item["format"]
        assert media_path.stem == media["sha256"]
        assert media["byteSize"] == media_path.stat().st_size
        assert media["sha256"] == hashlib.sha256(media_path.read_bytes()).hexdigest()
        assert "clipStartMs" not in media
        assert "clipEndMs" not in media
