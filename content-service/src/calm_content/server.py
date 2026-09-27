from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit

from .contract import ContractError, decode_manifest, decode_pack
from .publication import sha256_bytes
from .validation import validate_manifest, validate_pack


PACK_PATH_RE = re.compile(
    r"^/v1/packs/(?P<version>[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+)\.json$"
)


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
            self._send_json(404, {"error": "not_found"}, "no-store", head_only)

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
