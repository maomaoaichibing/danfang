from __future__ import annotations

import hashlib
import json
import os
from datetime import datetime, timezone
from pathlib import Path
import subprocess
import sys

from calm_content.contract import ContentFormat, decode_pack
from calm_content.validation import validate_pack, validate_publishable_v3


REPO_ROOT = Path(__file__).resolve().parents[2]
COMPOSER = REPO_ROOT / "content-source" / "v3" / "compose_production_candidate.py"
V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"
V3_FIXTURE = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"


def _source_inputs(tmp_path: Path) -> tuple[Path, Path]:
    audio = b"reviewed beixiaohe interpretation audio"
    digest = hashlib.sha256(audio).hexdigest()
    audio_root = tmp_path / "audio"
    audio_root.mkdir()
    (audio_root / f"{digest}.m4a").write_bytes(audio)
    catalog = {
        "contentVersion": 25,
        "sutras": [
            {
                "id": "heart",
                "title": "心经",
                "sourceURL": "https://cbeta.example/T0251",
                "sections": [
                    {
                        "id": "heart-01",
                        "heading": "照见五蕴",
                        "interpretation": "第一段解释。",
                    }
                ],
                "interpretationAudio": {
                    "url": "https://legacy.example/audio.m4a",
                    "sha256": digest,
                    "segments": [
                        {"sectionID": "heart-01", "start": 0, "end": 20}
                    ],
                },
            }
        ],
    }
    catalog_path = tmp_path / "catalog.json"
    catalog_path.write_text(json.dumps(catalog, ensure_ascii=False), encoding="utf-8")
    return catalog_path, audio_root


def _run_composer(
    tmp_path: Path,
    *,
    allow_missing_video: bool = False,
    video_item: Path | None = None,
    test_video: bool = False,
) -> tuple[subprocess.CompletedProcess[str], Path]:
    catalog_path, audio_root = _source_inputs(tmp_path)
    output = tmp_path / "candidate.json"
    command = [
        sys.executable,
        str(COMPOSER),
        "--v2-pack",
        str(V2_PACK),
        "--catalog",
        str(catalog_path),
        "--audio-root",
        str(audio_root),
        "--media-base-url",
        "https://media.example/production",
        "--output",
        str(output),
        "--content-version",
        "2026.10.01.1",
        "--pack-id",
        "danfang-cn-2026-10-01-01",
        "--generated-at",
        "2026-10-01T12:00:00+09:00",
    ]
    if allow_missing_video:
        command.append("--allow-missing-video")
    if video_item is not None:
        command.extend(["--video-item", str(video_item)])
    if test_video:
        command.append("--test-video")
    env = dict(os.environ)
    env["PYTHONPATH"] = str(REPO_ROOT / "content-service" / "src")
    return (
        subprocess.run(command, capture_output=True, text=True, check=False, env=env),
        output,
    )


def test_pre_video_candidate_preserves_the_reviewed_sixty_item_library(tmp_path: Path) -> None:
    result, output = _run_composer(tmp_path, allow_missing_video=True)

    assert result.returncode == 0, result.stderr
    pack = decode_pack(output.read_bytes())
    counts = {
        content_format: sum(item.format is content_format for item in pack.items)
        for content_format in (
            ContentFormat.BREATHING,
            ContentFormat.TEXT,
            ContentFormat.VIDEO,
            ContentFormat.AUDIO,
        )
    }
    audio = next(item for item in pack.items if item.format is ContentFormat.AUDIO)

    assert counts == {
        ContentFormat.BREATHING: 10,
        ContentFormat.TEXT: 50,
        ContentFormat.VIDEO: 0,
        ContentFormat.AUDIO: 1,
    }
    assert audio.media.media_url == (
        f"https://media.example/production/audio/{audio.media.sha256}.m4a"
    )
    assert pack.daily_pool is not None
    assert pack.daily_pool.format_weights[ContentFormat.VIDEO] == 0
    assert pack.daily_pool.max_per_format == {ContentFormat.BREATHING: 1}
    assert pack.daily_pool.policy_version == 2


def test_formal_candidate_refuses_to_substitute_an_unapproved_video(tmp_path: Path) -> None:
    result, output = _run_composer(tmp_path)

    assert result.returncode != 0
    assert "approved video item is required" in result.stderr
    assert not output.exists()


def test_formal_candidate_with_video_has_four_positive_formats(tmp_path: Path) -> None:
    fixture = json.loads(V3_FIXTURE.read_text(encoding="utf-8"))
    video = next(item for item in fixture["items"] if item["format"] == "video")
    media = video["content"]["media"]
    media["mediaUrl"] = (
        f"https://media.example/production/video/{media['sha256']}.mp4"
    )
    media["posterUrl"] = "https://media.example/production/poster/video.webp"
    media["subtitleUrl"] = "https://media.example/production/subtitle/video.vtt"
    video_item = tmp_path / "video-item.json"
    video_item.write_text(json.dumps(video, ensure_ascii=False), encoding="utf-8")

    result, output = _run_composer(tmp_path, video_item=video_item)

    assert result.returncode == 0, result.stderr
    pack = decode_pack(output.read_bytes())
    now = datetime(2026, 10, 1, 4, 0, tzinfo=timezone.utc)
    validate_pack(pack, pack.content_version, app_version=3, now=now)
    validate_publishable_v3(pack, now)
    assert pack.daily_pool is not None
    assert all(weight > 0 for weight in pack.daily_pool.format_weights.values())
    assert {item.format for item in pack.items} == {
        ContentFormat.BREATHING,
        ContentFormat.TEXT,
        ContentFormat.VIDEO,
        ContentFormat.AUDIO,
    }


def test_formal_candidate_rejects_video_outside_the_danfang_media_base(tmp_path: Path) -> None:
    fixture = json.loads(V3_FIXTURE.read_text(encoding="utf-8"))
    video = next(item for item in fixture["items"] if item["format"] == "video")
    video_item = tmp_path / "video-item.json"
    video_item.write_text(json.dumps(video, ensure_ascii=False), encoding="utf-8")

    result, output = _run_composer(tmp_path, video_item=video_item)

    assert result.returncode != 0
    assert "video media URLs must be inside the configured media base" in result.stderr
    assert not output.exists()


def test_test_video_candidate_is_marked_non_publishable(tmp_path: Path) -> None:
    fixture = json.loads(V3_FIXTURE.read_text(encoding="utf-8"))
    video = next(item for item in fixture["items"] if item["format"] == "video")
    media = video["content"]["media"]
    media["mediaUrl"] = (
        f"https://media.example/production/video/{media['sha256']}.mp4"
    )
    media["posterUrl"] = "https://media.example/production/poster/video.webp"
    media["subtitleUrl"] = "https://media.example/production/subtitle/video.vtt"
    video_item = tmp_path / "video-item.json"
    video_item.write_text(json.dumps(video, ensure_ascii=False), encoding="utf-8")

    result, output = _run_composer(tmp_path, video_item=video_item, test_video=True)

    assert result.returncode == 0, result.stderr
    assert json.loads(output.read_text(encoding="utf-8"))["candidateStatus"] == "test_only"
    assert "mode=test-video" in result.stdout


def test_testing_only_video_requires_test_video_mode(tmp_path: Path) -> None:
    fixture = json.loads(V3_FIXTURE.read_text(encoding="utf-8"))
    video = next(item for item in fixture["items"] if item["format"] == "video")
    media = video["content"]["media"]
    media["mediaUrl"] = (
        f"https://media.example/production/video/{media['sha256']}.mp4"
    )
    media["posterUrl"] = "https://media.example/production/poster/video.webp"
    media["subtitleUrl"] = "https://media.example/production/subtitle/video.vtt"
    video["testingOnly"] = True
    video_item = tmp_path / "video-item.json"
    video_item.write_text(json.dumps(video, ensure_ascii=False), encoding="utf-8")

    result, output = _run_composer(tmp_path, video_item=video_item)

    assert result.returncode != 0
    assert "testing-only video requires --test-video" in result.stderr
    assert not output.exists()
