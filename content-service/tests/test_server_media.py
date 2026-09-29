from __future__ import annotations

from contextlib import contextmanager
from http.client import HTTPConnection
from pathlib import Path
from threading import Thread
from typing import Iterator

import pytest

from calm_content.server import RangeNotSatisfiable, ServerConfig, create_server, parse_single_range


BODY = b"0123456789abcdefghijklmnopqrstuvwxyz"


@contextmanager
def running_media_server(tmp_path: Path) -> Iterator[tuple[str, int]]:
    media = tmp_path / "public" / "media"
    media.mkdir(parents=True)
    (media / "sample.mp4").write_bytes(BODY)
    server = create_server(ServerConfig(tmp_path / "public", "127.0.0.1", 0))
    thread = Thread(target=server.serve_forever, daemon=True)
    thread.start()
    host, port = server.server_address
    try:
        yield host, port
    finally:
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)


def raw_request(host: str, port: int, target: str, *, method: str = "GET", range_value: str | None = None):
    connection = HTTPConnection(host, port, timeout=2)
    headers = {} if range_value is None else {"Range": range_value}
    connection.request(method, target, headers=headers)
    response = connection.getresponse()
    body = response.read()
    headers_result = dict(response.getheaders())
    status = response.status
    connection.close()
    return status, headers_result, body


@pytest.mark.parametrize(
    ("header", "expected"),
    [
        ("bytes=0-0", (0, 0)),
        ("bytes=10-", (10, len(BODY) - 1)),
        ("bytes=-10", (len(BODY) - 10, len(BODY) - 1)),
        ("bytes=30-99", (30, len(BODY) - 1)),
    ],
)
def test_parse_single_range_accepts_supported_forms(header: str, expected: tuple[int, int]) -> None:
    assert parse_single_range(header, len(BODY)) == expected


@pytest.mark.parametrize("header", ["bytes=99-", "bytes=4-2", "bytes=0-1,3-4", "items=0-1"])
def test_parse_single_range_rejects_invalid_or_unsatisfiable(header: str) -> None:
    with pytest.raises(RangeNotSatisfiable):
        parse_single_range(header, len(BODY))


def test_media_full_get_and_head_have_exact_headers(tmp_path: Path) -> None:
    with running_media_server(tmp_path) as (host, port):
        status, headers, body = raw_request(host, port, "/media/sample.mp4")
        head_status, head_headers, head_body = raw_request(host, port, "/media/sample.mp4", method="HEAD")

    assert status == 200
    assert body == BODY
    assert headers["Content-Type"] == "video/mp4"
    assert headers["Content-Length"] == str(len(BODY))
    assert headers["Accept-Ranges"] == "bytes"
    assert head_status == 200
    assert head_headers["Content-Length"] == str(len(BODY))
    assert head_body == b""


def test_media_range_returns_exact_206_contract(tmp_path: Path) -> None:
    with running_media_server(tmp_path) as (host, port):
        status, headers, body = raw_request(host, port, "/media/sample.mp4", range_value="bytes=10-19")

    assert status == 206
    assert headers["Content-Range"] == f"bytes 10-19/{len(BODY)}"
    assert headers["Content-Length"] == "10"
    assert headers["Accept-Ranges"] == "bytes"
    assert body == BODY[10:20]


def test_media_unsatisfiable_range_returns_416(tmp_path: Path) -> None:
    with running_media_server(tmp_path) as (host, port):
        status, headers, body = raw_request(host, port, "/media/sample.mp4", range_value="bytes=99-")

    assert status == 416
    assert headers["Content-Range"] == f"bytes */{len(BODY)}"
    assert body == b""


@pytest.mark.parametrize(
    "target",
    [
        "/media/../v1/manifest.json",
        "/media/%2e%2e%2fv1%2fmanifest.json",
        "/media/sample.mp4%2f..%2fmanifest.json",
    ],
)
def test_media_traversal_returns_404(tmp_path: Path, target: str) -> None:
    with running_media_server(tmp_path) as (host, port):
        status, _, _ = raw_request(host, port, target)

    assert status == 404
