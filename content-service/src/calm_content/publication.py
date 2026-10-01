from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime
import hashlib
import json
import os
from pathlib import Path
import tempfile

from .contract import ContractError, Manifest, decode_pack
from .media_validation import MediaProbe, validate_media_assets
from .validation import validate_manifest, validate_pack, validate_publishable_v3


@dataclass(frozen=True)
class PublicationError(RuntimeError):
    code: str
    message: str

    def __str__(self) -> str:
        return f"{self.code}: {self.message}"


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def publish_pack(
    candidate: Path,
    releases_dir: Path,
    public_dir: Path,
    base_url: str,
    min_app_version: int,
    now: datetime,
    *,
    replace_file: Callable[[Path, Path], None] = os.replace,
    media_probe: MediaProbe | None = None,
) -> Manifest:
    try:
        raw = candidate.read_bytes()
        raw_root = json.loads(raw)
        if isinstance(raw_root, dict) and raw_root.get("candidateStatus") == "test_only":
            raise ContractError(
                "test_only_candidate",
                "$pack.candidateStatus",
                "test-only content can never be published",
            )
        pack = decode_pack(raw)
        validate_pack(
            pack,
            expected_version=pack.content_version,
            app_version=min_app_version,
            now=now,
        )
        if pack.schema_version == 3:
            validate_publishable_v3(pack, now)
            if media_probe is None:
                raise ContractError(
                    "media_probe_required",
                    "$pack.items",
                    "schema 3 publication requires a media probe",
                )
            validate_media_assets(pack, media_probe)
    except (OSError, ContractError, json.JSONDecodeError) as error:
        raise PublicationError("invalid_candidate", str(error)) from error

    digest = sha256_bytes(raw)
    pack_url = f"{base_url.rstrip('/')}/v1/packs/{pack.content_version}.json"
    manifest = Manifest(
        schema_version=1,
        content_version=pack.content_version,
        min_app_version=min_app_version,
        pack_url=pack_url,
        sha256=digest,
        published_at=now,
    )
    try:
        validate_manifest(manifest)
    except ContractError as error:
        raise PublicationError("invalid_manifest", str(error)) from error

    releases_dir.mkdir(parents=True, exist_ok=True)
    public_dir.mkdir(parents=True, exist_ok=True)
    pack_destination = releases_dir / f"{pack.content_version}.json"
    if pack_destination.exists():
        if pack_destination.read_bytes() != raw:
            raise PublicationError(
                "version_immutable",
                f"content version {pack.content_version} already has different bytes",
            )
    else:
        _atomic_write(raw, pack_destination, replace_file, "pack_swap_failed")

    manifest_raw = json.dumps(
        {
            "schemaVersion": manifest.schema_version,
            "contentVersion": manifest.content_version,
            "minAppVersion": manifest.min_app_version,
            "packUrl": manifest.pack_url,
            "sha256": manifest.sha256,
            "publishedAt": manifest.published_at.isoformat(),
        },
        ensure_ascii=False,
        indent=2,
    ).encode("utf-8") + b"\n"
    _atomic_write(
        manifest_raw,
        public_dir / "manifest.json",
        replace_file,
        "manifest_swap_failed",
    )
    return manifest


def _atomic_write(
    raw: bytes,
    destination: Path,
    replace_file: Callable[[Path, Path], None],
    error_code: str,
) -> None:
    temporary_path: Path | None = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="wb",
            prefix=f".{destination.name}.",
            suffix=".tmp",
            dir=destination.parent,
            delete=False,
        ) as temporary:
            temporary.write(raw)
            temporary.flush()
            os.fsync(temporary.fileno())
            temporary_path = Path(temporary.name)
        replace_file(temporary_path, destination)
        temporary_path = None
        _fsync_directory(destination.parent)
    except OSError as error:
        if temporary_path is not None:
            temporary_path.unlink(missing_ok=True)
        raise PublicationError(error_code, str(error)) from error


def _fsync_directory(directory: Path) -> None:
    descriptor = os.open(directory, os.O_RDONLY)
    try:
        os.fsync(descriptor)
    finally:
        os.close(descriptor)
