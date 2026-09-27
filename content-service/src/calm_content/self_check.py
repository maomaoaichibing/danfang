from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone
import json
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from .contract import ContractError, decode_manifest, decode_pack
from .publication import sha256_bytes
from .validation import validate_manifest, validate_pack


@dataclass(frozen=True)
class CheckReport:
    ok: bool
    manifest_version: str | None
    item_count: int | None
    problems: tuple[str, ...]


def check_service(base_url: str, timeout_seconds: float = 5.0) -> CheckReport:
    root = base_url.rstrip("/")
    problems: list[str] = []

    try:
        health_raw = _fetch(f"{root}/healthz", timeout_seconds)
        health = json.loads(health_raw)
        if health != {"ok": True}:
            problems.append("health_invalid")
    except HTTPError as error:
        return CheckReport(False, None, None, (f"health_http_{error.code}",))
    except (OSError, TimeoutError, URLError, ValueError, json.JSONDecodeError):
        return CheckReport(False, None, None, ("health_unreachable",))

    try:
        _fetch(f"{root}/readyz", timeout_seconds)
    except HTTPError as error:
        problems.append(f"readiness_http_{error.code}")
    except (OSError, TimeoutError, URLError, ValueError):
        problems.append("readiness_unreachable")

    try:
        manifest_raw = _fetch(f"{root}/v1/manifest.json", timeout_seconds)
        manifest = decode_manifest(manifest_raw)
        validate_manifest(manifest)
    except HTTPError as error:
        problems.append(f"manifest_http_{error.code}")
        return CheckReport(False, None, None, tuple(problems))
    except (OSError, TimeoutError, URLError, ValueError):
        problems.append("manifest_unreachable")
        return CheckReport(False, None, None, tuple(problems))
    except ContractError as error:
        problems.append(error.code)
        return CheckReport(False, None, None, tuple(problems))

    try:
        pack_raw = _fetch(
            f"{root}/v1/packs/{manifest.content_version}.json",
            timeout_seconds,
        )
    except (HTTPError, OSError, TimeoutError, URLError, ValueError):
        problems.append("pack_unreachable")
        return CheckReport(False, manifest.content_version, None, tuple(problems))

    if sha256_bytes(pack_raw) != manifest.sha256:
        problems.append("digest_mismatch")

    item_count: int | None = None
    try:
        pack = decode_pack(pack_raw)
        item_count = len(pack.items)
        validate_pack(
            pack,
            expected_version=manifest.content_version,
            app_version=manifest.min_app_version,
            now=datetime.now(timezone.utc),
        )
    except ContractError as error:
        problems.append(error.code)
    else:
        if item_count != 24:
            problems.append("unexpected_item_count")

    return CheckReport(
        ok=not problems,
        manifest_version=manifest.content_version,
        item_count=item_count,
        problems=tuple(dict.fromkeys(problems)),
    )


def _fetch(url: str, timeout_seconds: float) -> bytes:
    request = Request(url, headers={"Accept": "application/json"})
    with urlopen(request, timeout=timeout_seconds) as response:
        return response.read()
