from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import mimetypes
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit

from .contract import ContractError, decode_manifest, decode_pack
from .publication import sha256_bytes
from .validation import validate_manifest, validate_pack


PACK_PATH_RE = re.compile(
    r"^/v1/packs/(?P<version>[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+)\.json$"
)


class RangeNotSatisfiable(ValueError):
    pass


def parse_single_range(value: str, size: int) -> tuple[int, int]:
    if size <= 0 or not value.startswith("bytes=") or "," in value:
        raise RangeNotSatisfiable(value)
    spec = value.removeprefix("bytes=")
    if "-" not in spec:
        raise RangeNotSatisfiable(value)
    start_text, end_text = spec.split("-", 1)
    try:
        if not start_text:
            suffix = int(end_text)
            if suffix <= 0:
                raise RangeNotSatisfiable(value)
            start = max(0, size - suffix)
            return start, size - 1
        start = int(start_text)
        end = size - 1 if not end_text else min(int(end_text), size - 1)
    except ValueError as error:
        raise RangeNotSatisfiable(value) from error
    if start < 0 or start >= size or end < start:
        raise RangeNotSatisfiable(value)
    return start, end


@dataclass(frozen=True)
class ServerConfig:
    public_dir: Path
    host: str
    port: int


def create_server(config: ServerConfig) -> ThreadingHTTPServer:
    public_dir = config.public_dir

    class CalmContentHandler(BaseHTTPRequestHandler):
        def do_GET(self) -> None:
            self._route(head_only=False)

        def do_HEAD(self) -> None:
            self._route(head_only=True)

        def _route(self, *, head_only: bool) -> None:
            path = unquote(urlsplit(self.path).path)
            if path == "/healthz":
                self._send_json(200, {"ok": True}, "no-store", head_only)
                return
            if path == "/readyz":
                status, payload = _readiness(public_dir)
                self._send_json(status, payload, "no-store", head_only)
                return
            if path == "/v1/manifest.json":
                self._send_file(
                    public_dir / "v1" / "manifest.json",
                    "no-store",
                    head_only,
                )
                return
            match = PACK_PATH_RE.fullmatch(path)
            if match is not None:
                version = match.group("version")
                self._send_file(
                    public_dir / "v1" / "packs" / f"{version}.json",
                    "public, max-age=31536000, immutable",
                    head_only,
                )
                return
            if path.startswith("/media/"):
                self._send_media(path, head_only)
                return
            self._send_json(404, {"error": "not_found"}, "no-store", head_only)

        def _send_media(self, request_path: str, head_only: bool) -> None:
            relative = request_path.removeprefix("/media/")
            parts = Path(relative).parts
            if not relative or ".." in parts or "\\" in relative or "\x00" in relative:
                self._send_json(404, {"error": "not_found"}, "no-store", head_only)
                return
            media_root = (public_dir / "media").resolve()
            candidate = (media_root / relative).resolve()
            if candidate == media_root or media_root not in candidate.parents:
                self._send_json(404, {"error": "not_found"}, "no-store", head_only)
                return
            try:
                size = candidate.stat().st_size
            except OSError:
                self._send_json(404, {"error": "not_found"}, "no-store", head_only)
                return
            content_type = mimetypes.guess_type(candidate.name)[0] or "application/octet-stream"
            range_value = self.headers.get("Range")
            if range_value is None:
                self._send_media_file(200, candidate, 0, size, content_type, head_only, None)
                return
            try:
                start, end = parse_single_range(range_value, size)
            except RangeNotSatisfiable:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{size}")
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            self._send_media_file(
                206,
                candidate,
                start,
                end - start + 1,
                content_type,
                head_only,
                f"bytes {start}-{end}/{size}",
            )

        def _send_media_file(
            self,
            status: int,
            path: Path,
            start: int,
            length: int,
            content_type: str,
            head_only: bool,
            content_range: str | None,
        ) -> None:
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Cache-Control", "public, max-age=31536000, immutable")
            self.send_header("Accept-Ranges", "bytes")
            if content_range is not None:
                self.send_header("Content-Range", content_range)
            self.send_header("Content-Length", str(length))
            self.end_headers()
            if not head_only:
                with path.open("rb") as source:
                    source.seek(start)
                    remaining = length
                    while remaining > 0:
                        chunk = source.read(min(64 * 1024, remaining))
                        if not chunk:
                            break
                        self.wfile.write(chunk)
                        remaining -= len(chunk)

        def _send_file(self, path: Path, cache_control: str, head_only: bool) -> None:
            try:
                raw = path.read_bytes()
            except OSError:
                self._send_json(404, {"error": "not_found"}, "no-store", head_only)
                return
            self._send_bytes(200, raw, cache_control, head_only)

        def _send_json(
            self,
            status: int,
            payload: dict[str, object],
            cache_control: str,
            head_only: bool,
        ) -> None:
            raw = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8") + b"\n"
            self._send_bytes(status, raw, cache_control, head_only)

        def _send_bytes(
            self,
            status: int,
            raw: bytes,
            cache_control: str,
            head_only: bool,
        ) -> None:
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Cache-Control", cache_control)
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            if not head_only:
                self.wfile.write(raw)

        def log_message(self, format: str, *args: object) -> None:
            return

    return ThreadingHTTPServer((config.host, config.port), CalmContentHandler)


def _readiness(public_dir: Path) -> tuple[int, dict[str, object]]:
    try:
        manifest_raw = (public_dir / "v1" / "manifest.json").read_bytes()
        manifest = decode_manifest(manifest_raw)
        validate_manifest(manifest)
    except OSError:
        return 503, {"ready": False, "error": "manifest_missing"}
    except ContractError as error:
        return 503, {"ready": False, "error": error.code}

    pack_path = public_dir / "v1" / "packs" / f"{manifest.content_version}.json"
    try:
        pack_raw = pack_path.read_bytes()
    except OSError:
        return 503, {"ready": False, "error": "pack_missing"}
    if sha256_bytes(pack_raw) != manifest.sha256:
        return 503, {"ready": False, "error": "digest_mismatch"}
    try:
        pack = decode_pack(pack_raw)
        validate_pack(
            pack,
            expected_version=manifest.content_version,
            app_version=manifest.min_app_version,
            now=datetime.now(timezone.utc),
        )
    except ContractError as error:
        return 503, {"ready": False, "error": error.code}
    return 200, {
        "ready": True,
        "contentVersion": manifest.content_version,
        "itemCount": len(pack.items),
    }
