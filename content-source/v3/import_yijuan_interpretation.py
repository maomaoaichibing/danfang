#!/usr/bin/env python3
from __future__ import annotations

import argparse
from decimal import Decimal, ROUND_HALF_UP
import hashlib
import json
from math import ceil
from pathlib import Path
import sys
from typing import Any


def millis(value: int | float) -> int:
    return int((Decimal(str(value)) * 1_000).quantize(Decimal("1"), rounding=ROUND_HALF_UP))


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        while chunk := handle.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def indexed_audio_files(audio_root: Path) -> dict[str, list[Path]]:
    if not audio_root.is_dir():
        return {}
    result: dict[str, list[Path]] = {}
    for path in sorted(audio_root.rglob("*.m4a")):
        if len(path.stem) == 64:
            result.setdefault(path.stem, []).append(path)
    return result


def verified_local_asset(candidates: list[Path], expected_sha256: str, sutra_id: str) -> Path:
    for candidate in candidates:
        if sha256(candidate) == expected_sha256:
            return candidate
    if candidates:
        raise ValueError(f"local audio SHA-256 mismatch for {sutra_id}: {candidates[0]}")
    raise ValueError(f"missing local audio asset for {sutra_id}: {expected_sha256}.m4a")


def build_audio_items(catalog: dict[str, Any], audio_root: Path, valid_from: str) -> list[dict[str, Any]]:
    local_assets = indexed_audio_files(audio_root)
    items: list[dict[str, Any]] = []
    for sutra in catalog["sutras"]:
        sutra_id = sutra["id"]
        title = sutra["title"]
        source_url = sutra["sourceURL"]
        sections = {section["id"]: section for section in sutra["sections"]}
        audio = sutra["interpretationAudio"]
        digest = audio["sha256"]
        local_path = verified_local_asset(local_assets.get(digest, []), digest, sutra_id)
        segments = audio["segments"]
        if {segment["sectionID"] for segment in segments} != set(sections):
            raise ValueError(f"section/audio segment mismatch for {sutra_id}")
        asset_duration = ceil(max(float(segment["end"]) for segment in segments))
        for segment in segments:
            section = sections[segment["sectionID"]]
            start_ms = millis(segment["start"])
            end_ms = millis(segment["end"])
            if end_ms <= start_ms:
                raise ValueError(f"invalid audio segment for {section['id']}")
            items.append(
                {
                    "id": f"audio-yijuan-{section['id']}",
                    "revision": 1,
                    "template": "audio_player",
                    "method": "eastern_thought",
                    "format": "audio",
                    "states": ["rumination", "uncertainty"],
                    "intensity": "gentle",
                    "durationSeconds": (end_ms - start_ms + 999) // 1_000,
                    "randomSafe": True,
                    "enabled": True,
                    "validFrom": valid_from,
                    "validUntil": None,
                    "presentation": {
                        "paletteId": "warm-paper-sage",
                        "visualAnchorId": "brand-breath-ring",
                    },
                    "content": {
                        "title": f"《{title}》· {section['heading']}",
                        "lead": "北小河 · 佛经解释",
                        "media": {
                            "mediaUrl": audio["url"],
                            "mimeType": "audio/mp4",
                            "durationSeconds": asset_duration,
                            "byteSize": local_path.stat().st_size,
                            "sha256": digest,
                            "clipStartMs": start_ms,
                            "clipEndMs": end_ms,
                            "transcript": section["interpretation"],
                        },
                        "source": {"title": title, "url": source_url},
                        "rights": "owned",
                        "modernNote": "解释音频来自北小河同版本内容目录。",
                    },
                }
            )
    return items


def build_pack(
    catalog: dict[str, Any],
    base_pack: dict[str, Any],
    audio_root: Path,
    content_version: str | None,
    pack_id: str | None,
    generated_at: str | None,
) -> dict[str, Any]:
    result = dict(base_pack)
    result["contentVersion"] = content_version or base_pack["contentVersion"]
    result["packId"] = pack_id or base_pack["packId"]
    result["generatedAt"] = generated_at or base_pack["generatedAt"]
    result["dailyPool"] = dict(base_pack["dailyPool"])
    result["dailyPool"]["formatWeights"] = dict(base_pack["dailyPool"]["formatWeights"])
    result["dailyPool"]["formatWeights"]["video"] = 0
    preserved = [item for item in base_pack["items"] if item.get("format") != "audio"]
    valid_from = min(item["validFrom"] for item in preserved)
    result["items"] = preserved + build_audio_items(catalog, audio_root, valid_from)
    return result


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Import Beixiaohe interpretation chapter clips")
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--audio-root", type=Path, required=True)
    parser.add_argument("--input-pack", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--content-version")
    parser.add_argument("--pack-id")
    parser.add_argument("--generated-at")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
        base_pack = json.loads(args.input_pack.read_text(encoding="utf-8"))
        result = build_pack(
            catalog,
            base_pack,
            args.audio_root,
            args.content_version,
            args.pack_id,
            args.generated_at,
        )
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(
            json.dumps(result, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )
    except (KeyError, OSError, TypeError, ValueError, json.JSONDecodeError) as error:
        print(f"import failed: {error}", file=sys.stderr)
        return 1
    audio_count = sum(item.get("format") == "audio" for item in result["items"])
    print(f"wrote {args.output} audio_items={audio_count}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
