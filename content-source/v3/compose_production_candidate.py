#!/usr/bin/env python3
from __future__ import annotations

import argparse
from copy import deepcopy
from datetime import datetime
import json
from pathlib import Path
import sys
from typing import Any
from urllib.parse import urlparse

from calm_content.contract import ContractError, decode_pack
from calm_content.validation import validate_pack, validate_publishable_v3

from import_yijuan_interpretation import build_audio_items


FORMAT_WEIGHTS_WITH_VIDEO = {
    "breathing": 25,
    "text": 45,
    "video": 15,
    "audio": 15,
}


def _required_object(path: Path) -> dict[str, Any]:
    value = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(value, dict):
        raise ValueError(f"expected a JSON object: {path}")
    return value


def _validate_media_base_url(value: str) -> str:
    parsed = urlparse(value)
    if parsed.scheme != "https" or not parsed.hostname:
        raise ValueError("media base URL must be HTTPS")
    return value.rstrip("/")


def _is_inside_media_base(url: object, media_base_url: str) -> bool:
    if not isinstance(url, str):
        return False
    candidate = urlparse(url)
    base = urlparse(media_base_url)
    base_path = base.path.rstrip("/") + "/"
    return (
        candidate.scheme == base.scheme
        and candidate.netloc == base.netloc
        and candidate.path.startswith(base_path)
    )


def _validate_video_urls(video_item: dict[str, Any], media_base_url: str) -> None:
    try:
        media = video_item["content"]["media"]
    except (KeyError, TypeError) as error:
        raise ValueError("approved video item is missing media metadata") from error
    urls = [media.get("mediaUrl"), media.get("posterUrl")]
    if media.get("subtitleUrl") is not None:
        urls.append(media["subtitleUrl"])
    if not all(_is_inside_media_base(url, media_base_url) for url in urls):
        raise ValueError("video media URLs must be inside the configured media base")


def _upgrade_v2_items(v2_pack: dict[str, Any]) -> list[dict[str, Any]]:
    if v2_pack.get("schemaVersion") != 2:
        raise ValueError("reviewed text library must use schema v2")
    raw_items = v2_pack.get("items")
    if not isinstance(raw_items, list):
        raise ValueError("reviewed text library items must be an array")
    result: list[dict[str, Any]] = []
    for index, raw_item in enumerate(raw_items):
        if not isinstance(raw_item, dict):
            raise ValueError(f"reviewed item {index} must be an object")
        item = deepcopy(raw_item)
        item["format"] = "breathing" if item.get("template") == "breath_orb" else "text"
        result.append(item)
    return result


def _catalog_with_immutable_audio_urls(
    catalog: dict[str, Any],
    media_base_url: str,
) -> dict[str, Any]:
    result = deepcopy(catalog)
    sutras = result.get("sutras")
    if not isinstance(sutras, list):
        raise ValueError("YiJuan catalog sutras must be an array")
    for index, sutra in enumerate(sutras):
        if not isinstance(sutra, dict) or not isinstance(sutra.get("interpretationAudio"), dict):
            raise ValueError(f"YiJuan sutra {index} is missing interpretation audio")
        audio = sutra["interpretationAudio"]
        digest = audio.get("sha256")
        if not isinstance(digest, str) or len(digest) != 64:
            raise ValueError(f"YiJuan sutra {index} has an invalid audio SHA-256")
        audio["url"] = f"{media_base_url}/audio/{digest}.m4a"
    return result


def build_candidate(
    *,
    v2_pack: dict[str, Any],
    catalog: dict[str, Any],
    audio_root: Path,
    media_base_url: str,
    content_version: str,
    pack_id: str,
    generated_at: str,
    video_item: dict[str, Any] | None,
    allow_missing_video: bool,
    test_video: bool,
) -> dict[str, Any]:
    media_base_url = _validate_media_base_url(media_base_url)
    if video_item is None and not allow_missing_video:
        raise ValueError("approved video item is required for a formal candidate")
    if test_video and video_item is None:
        raise ValueError("test-video mode requires a video item")
    if video_item is not None and video_item.get("format") != "video":
        raise ValueError("approved video item must have format=video")
    if video_item is not None and video_item.get("testingOnly") is True and not test_video:
        raise ValueError("testing-only video requires --test-video")
    if video_item is not None:
        _validate_video_urls(video_item, media_base_url)

    upgraded_items = _upgrade_v2_items(v2_pack)
    valid_from = min(item["validFrom"] for item in upgraded_items)
    immutable_catalog = _catalog_with_immutable_audio_urls(catalog, media_base_url)
    audio_items = build_audio_items(immutable_catalog, audio_root, valid_from)
    items = upgraded_items + audio_items
    weights = dict(FORMAT_WEIGHTS_WITH_VIDEO)
    if video_item is None:
        weights["video"] = 0
    else:
        items.append(deepcopy(video_item))

    candidate = {
        "schemaVersion": 3,
        "packId": pack_id,
        "contentVersion": content_version,
        "generatedAt": generated_at,
        "dailyPool": {
            "minItems": 3,
            "maxItems": 7,
            "formatWeights": weights,
            "maxPerFormat": {"breathing": 1},
            "avoidSingleFormat": True,
            "policyVersion": 2,
        },
        "items": items,
    }
    if test_video:
        candidate["candidateStatus"] = "test_only"
    raw = (json.dumps(candidate, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode(
        "utf-8"
    )
    decoded = decode_pack(raw)
    validation_time = datetime.fromisoformat(generated_at.replace("Z", "+00:00"))
    if validation_time.tzinfo is None:
        raise ValueError("generated-at must include a timezone")
    validate_pack(decoded, content_version, app_version=3, now=validation_time)
    validate_publishable_v3(decoded, validation_time)
    return candidate


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Compose the reviewed Danfang v2 library and YiJuan clips into a v3 candidate"
    )
    parser.add_argument("--v2-pack", type=Path, required=True)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--audio-root", type=Path, required=True)
    parser.add_argument("--media-base-url", required=True)
    parser.add_argument("--video-item", type=Path)
    parser.add_argument(
        "--test-video",
        action="store_true",
        help="mark the output test_only so publication must reject it",
    )
    parser.add_argument("--allow-missing-video", action="store_true")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--content-version", required=True)
    parser.add_argument("--pack-id", required=True)
    parser.add_argument("--generated-at", required=True)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        video_item = _required_object(args.video_item) if args.video_item is not None else None
        candidate = build_candidate(
            v2_pack=_required_object(args.v2_pack),
            catalog=_required_object(args.catalog),
            audio_root=args.audio_root,
            media_base_url=args.media_base_url,
            content_version=args.content_version,
            pack_id=args.pack_id,
            generated_at=args.generated_at,
            video_item=video_item,
            allow_missing_video=args.allow_missing_video,
            test_video=args.test_video,
        )
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(
            json.dumps(candidate, ensure_ascii=False, sort_keys=True, indent=2) + "\n",
            encoding="utf-8",
        )
    except (ContractError, KeyError, OSError, TypeError, ValueError, json.JSONDecodeError) as error:
        print(f"candidate composition failed: {error}", file=sys.stderr)
        return 1

    counts: dict[str, int] = {key: 0 for key in FORMAT_WEIGHTS_WITH_VIDEO}
    for item in candidate["items"]:
        counts[item["format"]] += 1
    mode = "test-video" if args.test_video else "formal" if video_item is not None else "pre-video"
    print(
        f"wrote {args.output} mode={mode} items={len(candidate['items'])} "
        + " ".join(f"{key}={value}" for key, value in counts.items())
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
