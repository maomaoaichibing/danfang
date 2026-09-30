from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
import json
import os
from pathlib import Path
import re
import shutil
import tempfile
from typing import Callable, Mapping
from urllib.parse import urlparse
import uuid

from .contract import ContractError, RuntimeMediaItem, decode_manifest, decode_pack
from .publication import sha256_bytes
from .self_check import CheckReport
from .validation import validate_manifest, validate_pack


RELEASE_ID_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")


class ReleaseBundleError(RuntimeError):
    def __init__(self, code: str, message: str) -> None:
        self.code = code
        self.message = message
        super().__init__(f"{code}: {message}")


@dataclass(frozen=True)
class ReleaseBundle:
    release_id: str
    root: Path
    manifest_path: Path
    pack_path: Path
    metadata_path: Path
    metadata: Mapping[str, object]


@dataclass(frozen=True)
class SwitchResult:
    switched: bool
    current: Path
    previous: Path | None
    problems: tuple[str, ...]


def build_release_bundle(
    public_root: Path,
    release_root: Path,
    release_id: str,
    built_at: datetime,
) -> ReleaseBundle:
    if not RELEASE_ID_PATTERN.fullmatch(release_id):
        raise ReleaseBundleError("invalid_release_id", "release ID is not a safe path segment")
    if built_at.tzinfo is None:
        raise ReleaseBundleError("invalid_built_at", "build timestamp requires a timezone")
    try:
        manifest_raw = (public_root / "v1" / "manifest.json").read_bytes()
        manifest = decode_manifest(manifest_raw)
        validate_manifest(manifest)
        pack_source = public_root / "v1" / "packs" / f"{manifest.content_version}.json"
        pack_raw = pack_source.read_bytes()
        if sha256_bytes(pack_raw) != manifest.sha256:
            raise ReleaseBundleError("pack_digest_mismatch", "published pack digest does not match manifest")
        pack = decode_pack(pack_raw)
        validate_pack(
            pack,
            expected_version=manifest.content_version,
            app_version=manifest.min_app_version,
            now=built_at,
        )
    except ReleaseBundleError:
        raise
    except (OSError, ContractError) as error:
        raise ReleaseBundleError("invalid_public_tree", "published v1 tree is invalid") from error

    metadata: dict[str, object] = {
        "releaseId": release_id,
        "contentVersion": manifest.content_version,
        "manifestSha256": sha256_bytes(manifest_raw),
        "packSha256": sha256_bytes(pack_raw),
        "builtAt": built_at.isoformat(),
        "itemCount": len(pack.items),
        "mediaHosts": _media_hosts(pack.items),
    }
    metadata_raw = json.dumps(
        metadata,
        ensure_ascii=False,
        indent=2,
        sort_keys=True,
    ).encode("utf-8") + b"\n"

    release_root.mkdir(parents=True, exist_ok=True)
    destination = release_root / release_id
    temporary = Path(tempfile.mkdtemp(prefix=f".{release_id}.", dir=release_root))
    try:
        manifest_path = temporary / "public" / "v1" / "manifest.json"
        pack_path = temporary / "public" / "v1" / "packs" / f"{manifest.content_version}.json"
        metadata_path = temporary / "release.json"
        manifest_path.parent.mkdir(parents=True, exist_ok=True)
        pack_path.parent.mkdir(parents=True, exist_ok=True)
        manifest_path.write_bytes(manifest_raw)
        pack_path.write_bytes(pack_raw)
        metadata_path.write_bytes(metadata_raw)
        if destination.exists():
            if not _trees_have_same_bytes(temporary, destination):
                raise ReleaseBundleError(
                    "release_immutable_conflict",
                    "release ID already exists with different bytes",
                )
        else:
            os.replace(temporary, destination)
            temporary = destination
    finally:
        if temporary != destination:
            shutil.rmtree(temporary, ignore_errors=True)

    return ReleaseBundle(
        release_id=release_id,
        root=destination,
        manifest_path=destination / "public" / "v1" / "manifest.json",
        pack_path=destination / "public" / "v1" / "packs" / f"{manifest.content_version}.json",
        metadata_path=destination / "release.json",
        metadata=metadata,
    )


def guarded_switch(
    candidate: Path,
    current: Path,
    public_checker: Callable[[], CheckReport],
) -> SwitchResult:
    candidate = candidate.resolve(strict=True)
    if not candidate.is_dir():
        raise ReleaseBundleError("invalid_candidate", "candidate release must be a directory")
    current.parent.mkdir(parents=True, exist_ok=True)
    previous = current.resolve(strict=True) if current.is_symlink() else None
    if current.exists() and not current.is_symlink():
        raise ReleaseBundleError("invalid_current", "current must be a symlink")

    _replace_symlink(candidate, current)
    try:
        report = public_checker()
    except Exception:
        report = CheckReport(False, None, None, ("public_check_failed",))
    if report.ok:
        return SwitchResult(True, current, previous, ())

    if previous is None:
        current.unlink(missing_ok=True)
    else:
        _replace_symlink(previous, current)
    return SwitchResult(False, current, previous, report.problems)


def _replace_symlink(target: Path, link: Path) -> None:
    temporary = link.with_name(f".{link.name}.{uuid.uuid4().hex}.tmp")
    try:
        temporary.symlink_to(target)
        os.replace(temporary, link)
    finally:
        temporary.unlink(missing_ok=True)


def _media_hosts(items: tuple[object, ...]) -> list[str]:
    hosts: set[str] = set()
    for item in items:
        if not isinstance(item, RuntimeMediaItem):
            continue
        urls = (
            item.media.media_url,
            item.media.poster_url,
            item.media.artwork_url,
            item.media.subtitle_url,
        )
        for url in urls:
            if url:
                host = urlparse(url).hostname
                if host:
                    hosts.add(host.lower())
    return sorted(hosts)


def _trees_have_same_bytes(left: Path, right: Path) -> bool:
    left_files = sorted(path.relative_to(left) for path in left.rglob("*") if path.is_file())
    right_files = sorted(path.relative_to(right) for path in right.rglob("*") if path.is_file())
    return left_files == right_files and all(
        (left / relative).read_bytes() == (right / relative).read_bytes()
        for relative in left_files
    )
