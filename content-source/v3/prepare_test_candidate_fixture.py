#!/usr/bin/env python3
from __future__ import annotations

import argparse
from copy import deepcopy
import hashlib
import json
import os
from pathlib import Path
import shutil
import sys
from typing import Any
from urllib.parse import urlparse


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        while chunk := handle.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def _load_object(path: Path) -> dict[str, Any]:
    value = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(value, dict):
        raise ValueError(f"expected a JSON object: {path}")
    return value


def _debug_base_url(value: str) -> str:
    parsed = urlparse(value)
    if parsed.scheme != "http" or parsed.hostname not in {"127.0.0.1", "10.0.2.2", "localhost"}:
        raise ValueError("base URL must be a Debug loopback HTTP endpoint")
    return value.rstrip("/")


def _expected_digest_from_url(value: object, label: str) -> str:
    if not isinstance(value, str):
        raise ValueError(f"{label} URL is missing")
    stem = Path(urlparse(value).path).stem
    if len(stem) != 64 or any(character not in "0123456789abcdef" for character in stem):
        raise ValueError(f"{label} URL is not content-addressed")
    return stem


def _verified_file(path: Path, expected_digest: str, expected_size: int | None, label: str) -> Path:
    if not path.is_file():
        raise ValueError(f"{label} file is missing: {path}")
    if sha256(path) != expected_digest:
        raise ValueError(f"{label} SHA-256 mismatch")
    if expected_size is not None and path.stat().st_size != expected_size:
        raise ValueError(f"{label} byte size mismatch")
    return path


def _audio_index(audio_root: Path) -> dict[str, list[Path]]:
    result: dict[str, list[Path]] = {}
    if audio_root.is_dir():
        for path in sorted(audio_root.rglob("*.m4a")):
            if len(path.stem) == 64:
                result.setdefault(path.stem, []).append(path)
    return result


def _verified_audio(candidates: list[Path], digest: str, size: int) -> Path:
    for candidate in candidates:
        if candidate.stat().st_size == size and sha256(candidate) == digest:
            return candidate
    if candidates:
        raise ValueError(f"audio SHA-256 mismatch: {digest}")
    raise ValueError(f"audio file is missing: {digest}.m4a")


def _materialize(source: Path, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.exists():
        if destination.stat().st_size != source.stat().st_size or sha256(destination) != sha256(source):
            raise ValueError(f"debug media destination conflict: {destination}")
        return
    try:
        os.link(source, destination)
    except OSError:
        shutil.copy2(source, destination)


def prepare_fixture(
    *,
    candidate: dict[str, Any],
    audio_root: Path,
    video_file: Path | None,
    poster_file: Path | None,
    public_dir: Path,
    base_url: str,
) -> tuple[Path, Path]:
    base_url = _debug_base_url(base_url)
    items = candidate.get("items")
    if not isinstance(items, list):
        raise ValueError("candidate items must be an array")
    video_items = [item for item in items if isinstance(item, dict) and item.get("format") == "video"]
    candidate_status = candidate.get("candidateStatus")
    video_weight = candidate.get("dailyPool", {}).get("formatWeights", {}).get("video", 0)
    if video_items:
        if candidate_status != "test_only":
            raise ValueError("candidateStatus must be test_only")
        if len(video_items) != 1:
            raise ValueError("test candidate must contain exactly one video")
        if video_file is None or poster_file is None:
            raise ValueError("video and poster files are required for a video candidate")
    elif video_weight != 0:
        raise ValueError("candidate without video must set video weight to zero")
    elif video_file is not None or poster_file is not None:
        raise ValueError("video and poster files are not allowed without a video item")

    video_digest: str | None = None
    poster_digest: str | None = None
    video_source: Path | None = None
    poster_source: Path | None = None
    if video_items:
        video_media = video_items[0]["content"]["media"]
        video_digest = video_media["sha256"]
        video_source = _verified_file(video_file, video_digest, int(video_media["byteSize"]), "video")
        poster_digest = _expected_digest_from_url(video_media.get("posterUrl"), "poster")
        poster_source = _verified_file(poster_file, poster_digest, None, "poster")

    audio_files = _audio_index(audio_root)
    audio_sources: dict[str, Path] = {}
    for item in items:
        if not isinstance(item, dict) or item.get("format") != "audio":
            continue
        media = item["content"]["media"]
        digest = media["sha256"]
        if digest not in audio_sources:
            audio_sources[digest] = _verified_audio(
                audio_files.get(digest, []),
                digest,
                int(media["byteSize"]),
            )

    local_pack = deepcopy(candidate)
    media_root = public_dir / "media"
    if video_source is not None and poster_source is not None:
        _materialize(video_source, media_root / "video" / f"{video_digest}.mp4")
        _materialize(poster_source, media_root / "image" / f"{poster_digest}.webp")
    for digest, source in audio_sources.items():
        _materialize(source, media_root / "audio" / f"{digest}.m4a")

    for item in local_pack["items"]:
        content_format = item.get("format")
        if content_format == "video":
            media = item["content"]["media"]
            assert video_digest is not None and poster_digest is not None
            media["mediaUrl"] = f"{base_url}/media/video/{video_digest}.mp4"
            media["posterUrl"] = f"{base_url}/media/image/{poster_digest}.webp"
        elif content_format == "audio":
            media = item["content"]["media"]
            media["mediaUrl"] = f"{base_url}/media/audio/{media['sha256']}.m4a"

    version = local_pack["contentVersion"]
    pack_raw = (json.dumps(local_pack, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode(
        "utf-8"
    )
    pack_path = public_dir / "v1" / "packs" / f"{version}.json"
    pack_path.parent.mkdir(parents=True, exist_ok=True)
    pack_path.write_bytes(pack_raw)
    manifest = {
        "schemaVersion": 1,
        "contentVersion": version,
        "minAppVersion": 3,
        "packUrl": f"{base_url}/v1/packs/{version}.json",
        "sha256": hashlib.sha256(pack_raw).hexdigest(),
        "publishedAt": local_pack["generatedAt"],
    }
    manifest_path = public_dir / "v1" / "manifest.json"
    manifest_path.write_text(
        json.dumps(manifest, ensure_ascii=False, sort_keys=True, indent=2) + "\n",
        encoding="utf-8",
    )
    return pack_path, manifest_path


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Prepare a Debug-only local fixture from a test candidate")
    parser.add_argument("--candidate", type=Path, required=True)
    parser.add_argument("--audio-root", type=Path, required=True)
    parser.add_argument("--video-file", type=Path)
    parser.add_argument("--poster-file", type=Path)
    parser.add_argument("--public-dir", type=Path, required=True)
    parser.add_argument("--base-url", required=True)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        pack_path, manifest_path = prepare_fixture(
            candidate=_load_object(args.candidate),
            audio_root=args.audio_root,
            video_file=args.video_file,
            poster_file=args.poster_file,
            public_dir=args.public_dir,
            base_url=args.base_url,
        )
    except (KeyError, OSError, TypeError, ValueError, json.JSONDecodeError) as error:
        print(f"debug fixture failed: {error}", file=sys.stderr)
        return 1
    print(f"prepared pack={pack_path} manifest={manifest_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
