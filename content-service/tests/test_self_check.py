from __future__ import annotations

from contextlib import contextmanager
from datetime import datetime, timezone
import json
from pathlib import Path
from threading import Thread
from typing import Iterator
from urllib.error import HTTPError
from urllib.request import urlopen

import pytest

from calm_content.publication import publish_pack, sha256_bytes
from calm_content.self_check import check_service
from calm_content.server import ServerConfig, create_server


REPO_ROOT = Path(__file__).resolve().parents[2]
INITIAL_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v1.json"
INITIAL_V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"
SMALL_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v1.json"
NOW = datetime(2026, 9, 27, 4, 0, tzinfo=timezone.utc)
V2_NOW = datetime(2026, 9, 28, 8, 0, tzinfo=timezone.utc)


@contextmanager
def published_server(
    tmp_path: Path,
    candidate: Path = INITIAL_PACK,
    min_app_version: int = 1,
    now: datetime = NOW,
) -> Iterator[tuple[str, Path]]:
    public_root = tmp_path / "public"
    server = create_server(ServerConfig(public_dir=public_root, host="127.0.0.1", port=0))
    host, port = server.server_address
    base_url = f"http://{host}:{port}"
    publish_pack(
        candidate,
        public_root / "v1" / "packs",
        public_root / "v1",
        base_url=base_url.replace("http://", "https://"),
        min_app_version=min_app_version,
        now=now,
    )
    thread = Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield base_url, public_root
    finally:
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)


def test_self_check_accepts_valid_launch_pair(tmp_path: Path) -> None:
    with published_server(tmp_path) as (base_url, _):
        report = check_service(base_url)

    assert report.ok is True
    assert report.manifest_version == "2026.09.27.1"
    assert report.item_count == 24
    assert report.problems == ()


def test_self_check_accepts_valid_v2_launch_pair(tmp_path: Path) -> None:
    with published_server(
        tmp_path,
        INITIAL_V2_PACK,
        min_app_version=2,
        now=V2_NOW,
    ) as (base_url, _):
        report = check_service(base_url)

    assert report.ok is True
    assert report.manifest_version == "2026.09.28.1"
    assert report.item_count == 60
    assert report.problems == ()


def test_self_check_reports_unreachable_service() -> None:
    report = check_service("http://127.0.0.1:1", timeout_seconds=0.1)

    assert report.ok is False
    assert report.manifest_version is None
    assert report.item_count is None
    assert report.problems == ("health_unreachable",)


def test_self_check_reports_readyz_503(tmp_path: Path) -> None:
    with published_server(tmp_path) as (base_url, public_root):
        next((public_root / "v1" / "packs").iterdir()).unlink()
        report = check_service(base_url)

    assert report.ok is False
    assert "readiness_http_503" in report.problems
    assert "pack_unreachable" in report.problems


def test_self_check_reports_manifest_pack_version_mismatch(tmp_path: Path) -> None:
    with published_server(tmp_path) as (base_url, public_root):
        pack_path = next((public_root / "v1" / "packs").iterdir())
        payload = json.loads(pack_path.read_bytes())
        payload["contentVersion"] = "2026.09.27.2"
        changed_raw = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        pack_path.write_bytes(changed_raw)
        manifest_path = public_root / "v1" / "manifest.json"
        manifest = json.loads(manifest_path.read_bytes())
        manifest["sha256"] = sha256_bytes(changed_raw)
        manifest_path.write_text(json.dumps(manifest), encoding="utf-8")

        report = check_service(base_url)

    assert report.ok is False
    assert "content_version_mismatch" in report.problems


def test_self_check_reports_digest_mismatch(tmp_path: Path) -> None:
    with published_server(tmp_path) as (base_url, public_root):
        pack_path = next((public_root / "v1" / "packs").iterdir())
        pack_path.write_bytes(pack_path.read_bytes() + b" ")
        report = check_service(base_url)

    assert report.ok is False
    assert "digest_mismatch" in report.problems


def test_self_check_accepts_any_contract_valid_pack_size(tmp_path: Path) -> None:
    with published_server(tmp_path, SMALL_PACK) as (base_url, _):
        report = check_service(base_url)

    assert report.ok is True
    assert report.item_count == 2
    assert report.problems == ()


def test_health_can_stay_live_while_corrupt_pack_is_not_ready(tmp_path: Path) -> None:
    with published_server(tmp_path) as (base_url, public_root):
        pack_path = next((public_root / "v1" / "packs").iterdir())
        pack_path.write_bytes(b"not json")

        with urlopen(f"{base_url}/healthz", timeout=2) as health:
            assert health.status == 200
        with pytest.raises(HTTPError) as caught:
            urlopen(f"{base_url}/readyz", timeout=2)
        report = check_service(base_url)

    assert caught.value.code == 503
    assert report.ok is False
    assert "readiness_http_503" in report.problems
    assert "digest_mismatch" in report.problems
