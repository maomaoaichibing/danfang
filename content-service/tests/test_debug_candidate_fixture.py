from __future__ import annotations

import hashlib
import json
from pathlib import Path
import subprocess
import sys


REPO_ROOT = Path(__file__).resolve().parents[2]
PREPARER = REPO_ROOT / "content-source" / "v3" / "prepare_test_candidate_fixture.py"


def _sha256(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def _inputs(tmp_path: Path, *, status: str = "test_only") -> tuple[Path, Path, Path, Path]:
    video = b"android compatible video"
    poster = b"video poster"
    audio = b"beixiaohe audio"
    video_path = tmp_path / "test.mp4"
    poster_path = tmp_path / "test.webp"
    audio_root = tmp_path / "audio"
    audio_root.mkdir()
    video_path.write_bytes(video)
    poster_path.write_bytes(poster)
    (audio_root / f"{_sha256(audio)}.m4a").write_bytes(audio)
    candidate = {
        "schemaVersion": 3,
        "candidateStatus": status,
        "contentVersion": "2026.10.01.1",
        "packId": "test-candidate",
        "generatedAt": "2026-10-01T21:00:00+09:00",
        "dailyPool": {
            "minItems": 3,
            "maxItems": 7,
            "formatWeights": {"breathing": 1, "text": 1, "video": 1, "audio": 1},
            "avoidSingleFormat": True,
            "policyVersion": 1,
        },
        "items": [
            {
                "id": "video-test",
                "format": "video",
                "content": {
                    "media": {
                        "mediaUrl": f"https://media.example/production/video/{_sha256(video)}.mp4",
                        "sha256": _sha256(video),
                        "byteSize": len(video),
                        "posterUrl": f"https://media.example/production/image/{_sha256(poster)}.webp",
                    }
                },
            },
            {
                "id": "audio-test",
                "format": "audio",
                "content": {
                    "media": {
                        "mediaUrl": f"https://media.example/production/audio/{_sha256(audio)}.m4a",
                        "sha256": _sha256(audio),
                        "byteSize": len(audio),
                    }
                },
            },
        ],
    }
    candidate_path = tmp_path / "candidate.json"
    candidate_path.write_text(json.dumps(candidate, ensure_ascii=False), encoding="utf-8")
    return candidate_path, audio_root, video_path, poster_path


def _run(tmp_path: Path, *, status: str = "test_only", video_override: Path | None = None):
    candidate, audio_root, video, poster = _inputs(tmp_path, status=status)
    public = tmp_path / "public"
    result = subprocess.run(
        [
            sys.executable,
            str(PREPARER),
            "--candidate",
            str(candidate),
            "--audio-root",
            str(audio_root),
            "--video-file",
            str(video_override or video),
            "--poster-file",
            str(poster),
            "--public-dir",
            str(public),
            "--base-url",
            "http://127.0.0.1:18088",
        ],
        capture_output=True,
        text=True,
        check=False,
    )
    return result, public


def test_preparer_materializes_real_media_and_digest_closed_manifest(tmp_path: Path) -> None:
    result, public = _run(tmp_path)

    assert result.returncode == 0, result.stderr
    pack_path = public / "v1" / "packs" / "2026.10.01.1.json"
    pack_raw = pack_path.read_bytes()
    pack = json.loads(pack_raw)
    manifest = json.loads((public / "v1" / "manifest.json").read_bytes())
    video = next(item for item in pack["items"] if item["format"] == "video")
    audio = next(item for item in pack["items"] if item["format"] == "audio")

    assert pack["candidateStatus"] == "test_only"
    assert video["content"]["media"]["mediaUrl"].startswith(
        "http://127.0.0.1:18088/media/video/"
    )
    assert video["content"]["media"]["posterUrl"].startswith(
        "http://127.0.0.1:18088/media/image/"
    )
    assert audio["content"]["media"]["mediaUrl"].startswith(
        "http://127.0.0.1:18088/media/audio/"
    )
    assert manifest["sha256"] == _sha256(pack_raw)
    assert manifest["packUrl"] == (
        "http://127.0.0.1:18088/v1/packs/2026.10.01.1.json"
    )
    assert sum(path.is_file() for path in (public / "media").rglob("*")) == 3


def test_preparer_rejects_a_candidate_without_test_only_status(tmp_path: Path) -> None:
    result, public = _run(tmp_path, status="production")

    assert result.returncode != 0
    assert "candidateStatus must be test_only" in result.stderr
    assert not (public / "v1" / "manifest.json").exists()


def test_preparer_rejects_video_bytes_that_do_not_match_candidate(tmp_path: Path) -> None:
    wrong_video = tmp_path / "wrong.mp4"
    wrong_video.write_bytes(b"different bytes")

    result, public = _run(tmp_path, video_override=wrong_video)

    assert result.returncode != 0
    assert "video SHA-256 mismatch" in result.stderr
    assert not (public / "v1" / "manifest.json").exists()


def test_preparer_accepts_a_zero_video_candidate_without_video_arguments(tmp_path: Path) -> None:
    candidate, audio_root, _, _ = _inputs(tmp_path, status="pre_video")
    payload = json.loads(candidate.read_text(encoding="utf-8"))
    payload.pop("candidateStatus")
    payload["items"] = [item for item in payload["items"] if item["format"] != "video"]
    payload["dailyPool"]["formatWeights"]["video"] = 0
    candidate.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    public = tmp_path / "public-no-video"

    result = subprocess.run(
        [
            sys.executable,
            str(PREPARER),
            "--candidate",
            str(candidate),
            "--audio-root",
            str(audio_root),
            "--public-dir",
            str(public),
            "--base-url",
            "http://127.0.0.1:18088",
        ],
        capture_output=True,
        text=True,
        check=False,
    )

    assert result.returncode == 0, result.stderr
    pack = json.loads((public / "v1" / "packs" / "2026.10.01.1.json").read_bytes())
    assert {item["format"] for item in pack["items"]} == {"audio"}
    assert sum(path.is_file() for path in (public / "media").rglob("*")) == 1
