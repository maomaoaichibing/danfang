#!/usr/bin/env python3
"""Build an explicitly debug-only HTTP manifest for emulator integration tests."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import shutil
import subprocess


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--pack", type=Path, required=True)
    parser.add_argument("--public-dir", type=Path, required=True)
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--content-version", help="override the source version so an installed bundled pack does not suppress the update")
    args = parser.parse_args()

    pack = json.loads(args.pack.read_bytes())
    if args.content_version:
        pack["contentVersion"] = args.content_version
        if pack.get("schemaVersion") == 3:
            pack["packId"] = f"{pack.get('packId', 'local-pack')}-local-{args.content_version}"
    if pack.get("schemaVersion") == 3:
        _generate_media_fixture(pack, args.public_dir, args.base_url)
    raw = (json.dumps(pack, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    version = pack["contentVersion"]
    min_app_version = int(pack.get("schemaVersion", 1))
    digest = hashlib.sha256(raw).hexdigest()
    v1 = args.public_dir / "v1"
    packs = v1 / "packs"
    packs.mkdir(parents=True, exist_ok=True)
    (packs / f"{version}.json").write_bytes(raw)
    manifest = {
        "schemaVersion": 1,
        "contentVersion": version,
        "minAppVersion": min_app_version,
        "packUrl": f"{args.base_url.rstrip('/')}/v1/packs/{version}.json",
        "sha256": digest,
        "publishedAt": datetime.now(timezone.utc).isoformat(),
    }
    (v1 / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"prepared contentVersion={version} itemCount={len(pack['items'])} sha256={digest}")


def _generate_media_fixture(pack: dict, public_dir: Path, base_url: str) -> None:
    ffmpeg = shutil.which("ffmpeg")
    if ffmpeg is None:
        raise SystemExit("ffmpeg is required to generate the local multimedia fixture")
    media_dir = public_dir / "media"
    media_dir.mkdir(parents=True, exist_ok=True)
    video = media_dir / "sample-video.mp4"
    audio = media_dir / "sample-audio.m4a"
    poster = media_dir / "sample-poster.webp"
    subtitles = media_dir / "sample-subtitles.vtt"
    commands = [
        [
            ffmpeg,
            "-loglevel",
            "error",
            "-y",
            "-f",
            "lavfi",
            "-i",
            "color=c=#ebe7dc:s=360x640:d=4",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=220:duration=4",
            "-shortest",
            "-c:v",
            "libx264",
            "-pix_fmt",
            "yuv420p",
            "-c:a",
            "aac",
            str(video),
        ],
        [
            ffmpeg,
            "-loglevel",
            "error",
            "-y",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=174:duration=4",
            "-c:a",
            "aac",
            "-b:a",
            "96k",
            str(audio),
        ],
        [
            ffmpeg,
            "-loglevel",
            "error",
            "-y",
            "-f",
            "lavfi",
            "-i",
            "color=c=#ebe7dc:s=360x640",
            "-frames:v",
            "1",
            str(poster),
        ],
    ]
    for command in commands:
        subprocess.run(command, check=True)
    subtitles.write_text(
        "WEBVTT\n\n00:00.000 --> 00:04.000\n先看见变化，不急着得出结论。\n",
        encoding="utf-8",
    )

    media_base = f"{base_url.rstrip('/')}/media"
    for item in pack["items"]:
        content_format = item.get("format")
        if content_format not in {"video", "audio"}:
            continue
        media = item["content"]["media"]
        target = video if content_format == "video" else audio
        media["mediaUrl"] = f"{media_base}/{target.name}"
        media["durationSeconds"] = 4
        item["durationSeconds"] = 4
        media.pop("clipStartMs", None)
        media.pop("clipEndMs", None)
        media["byteSize"] = target.stat().st_size
        media["sha256"] = hashlib.sha256(target.read_bytes()).hexdigest()
        if content_format == "video":
            media["posterUrl"] = f"{media_base}/{poster.name}"
            media["subtitleUrl"] = f"{media_base}/{subtitles.name}"
            media["width"] = 360
            media["height"] = 640
        else:
            media["artworkUrl"] = f"{media_base}/{poster.name}"


if __name__ == "__main__":
    main()
