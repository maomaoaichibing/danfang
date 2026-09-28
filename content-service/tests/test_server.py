from __future__ import annotations

from contextlib import contextmanager
from datetime import datetime, timezone
from http.client import HTTPResponse
import json
from pathlib import Path
from threading import Thread
from typing import Iterator
from urllib.error import HTTPError
from urllib.request import Request, urlopen

import pytest

from calm_content.publication import publish_pack
from calm_content.server import ServerConfig, create_server


REPO_ROOT = Path(__file__).resolve().parents[2]
VALID_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v1.json"
VALID_V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"
NOW = datetime(2026, 9, 27, 4, 0, tzinfo=timezone.utc)


@contextmanager
def running_server(tmp_path: Path) -> Iterator[tuple[str, Path]]:
    public_root = tmp_path / "public"
    publish_pack(
        VALID_PACK,
        public_root / "v1" / "packs",
        public_root / "v1",
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
    )
    server = create_server(ServerConfig(public_dir=public_root, host="127.0.0.1", port=0))
    thread = Thread(target=server.serve_forever, daemon=True)
    thread.start()
    host, port = server.server_address
    try:
        yield f"http://{host}:{port}", public_root
    finally:
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)


def request(base_url: str, path: str, method: str = "GET") -> HTTPResponse:
    return urlopen(Request(f"{base_url}{path}", method=method), timeout=2)


def error_status(base_url: str, path: str) -> int:
    with pytest.raises(HTTPError) as caught:
        request(base_url, path)
    return caught.value.code


def test_health_and_readiness_are_live_json(tmp_path: Path) -> None:
    with running_server(tmp_path) as (base_url, _):
        with request(base_url, "/healthz") as response:
            health = json.load(response)
            assert response.status == 200
            assert response.headers["Content-Type"] == "application/json; charset=utf-8"
            assert response.headers["Cache-Control"] == "no-store"
            assert health == {"ok": True}
        with request(base_url, "/readyz") as response:
            readiness = json.load(response)
            assert response.status == 200
            assert readiness == {
                "ready": True,
                "contentVersion": "2026.09.27.1",
                "itemCount": 2,
            }


def test_manifest_and_pack_use_exact_cache_contract(tmp_path: Path) -> None:
    with running_server(tmp_path) as (base_url, public_root):
        with request(base_url, "/v1/manifest.json") as response:
            body = response.read()
            assert response.status == 200
            assert response.headers["Content-Type"] == "application/json; charset=utf-8"
            assert response.headers["Cache-Control"] == "no-store"
            assert body == (public_root / "v1" / "manifest.json").read_bytes()
        with request(base_url, "/v1/packs/2026.09.27.1.json") as response:
            body = response.read()
            assert response.status == 200
            assert response.headers["Content-Type"] == "application/json; charset=utf-8"
            assert response.headers["Cache-Control"] == "public, max-age=31536000, immutable"
            assert body == VALID_PACK.read_bytes()


@pytest.mark.parametrize(
    "path",
    [
        "/v1/packs/2026.09.27.99.json",
        "/v1/packs/../manifest.json",
        "/v1/packs/%2e%2e%2fmanifest.json",
        "/v1/packs/2026.09.27.1.json%2f..%2fmanifest.json",
    ],
)
def test_unknown_and_traversal_pack_paths_return_404(tmp_path: Path, path: str) -> None:
    with running_server(tmp_path) as (base_url, _):
        assert error_status(base_url, path) == 404


@pytest.mark.parametrize(
    ("path", "cache_control"),
    [
        ("/v1/manifest.json", "no-store"),
        ("/v1/packs/2026.09.27.1.json", "public, max-age=31536000, immutable"),
    ],
)
def test_head_matches_get_headers_without_body(
    tmp_path: Path,
    path: str,
    cache_control: str,
) -> None:
    with running_server(tmp_path) as (base_url, _):
        with request(base_url, path, method="GET") as get_response:
            expected_length = get_response.headers["Content-Length"]
            get_response.read()
        with request(base_url, path, method="HEAD") as head_response:
            assert head_response.status == 200
            assert head_response.headers["Content-Length"] == expected_length
            assert head_response.headers["Content-Type"] == "application/json; charset=utf-8"
            assert head_response.headers["Cache-Control"] == cache_control
            assert head_response.read() == b""


def test_readiness_reloads_and_rejects_digest_mismatch(tmp_path: Path) -> None:
    with running_server(tmp_path) as (base_url, public_root):
        pack_path = public_root / "v1" / "packs" / "2026.09.27.1.json"
        pack_path.write_bytes(pack_path.read_bytes() + b" ")

        with pytest.raises(HTTPError) as caught:
            request(base_url, "/readyz")
        payload = json.load(caught.value)
        assert caught.value.code == 503
        assert payload["ready"] is False
        assert payload["error"] == "digest_mismatch"


def test_readiness_accepts_published_v2_pack(tmp_path: Path) -> None:
    public_root = tmp_path / "public"
    publish_pack(
        VALID_V2_PACK,
        public_root / "v1" / "packs",
        public_root / "v1",
        base_url="https://content.example.invalid",
        min_app_version=2,
        now=datetime(2026, 9, 28, 8, 0, tzinfo=timezone.utc),
    )
    server = create_server(ServerConfig(public_dir=public_root, host="127.0.0.1", port=0))
    thread = Thread(target=server.serve_forever, daemon=True)
    thread.start()
    host, port = server.server_address
    try:
        with request(f"http://{host}:{port}", "/readyz") as response:
            assert json.load(response) == {
                "ready": True,
                "contentVersion": "2026.09.28.2",
                "itemCount": 60,
            }
    finally:
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)
