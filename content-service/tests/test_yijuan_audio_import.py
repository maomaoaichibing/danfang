from __future__ import annotations

import hashlib
import json
from pathlib import Path
import subprocess
import sys


REPO_ROOT = Path(__file__).resolve().parents[2]
IMPORTER = REPO_ROOT / "content-source" / "v3" / "import_yijuan_interpretation.py"
BASE_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"


def test_importer_builds_one_clipped_item_per_section(tmp_path: Path) -> None:
    audio = b"owned interpretation audio"
    digest = hashlib.sha256(audio).hexdigest()
    audio_root = tmp_path / "audio"
    audio_root.mkdir()
    stale = audio_root / "a-stale"
    current = audio_root / "b-current"
    stale.mkdir()
    current.mkdir()
    (stale / f"{digest}.m4a").write_bytes(b"")
    (current / f"{digest}.m4a").write_bytes(audio)
    catalog = {
        "contentVersion": 25,
        "sutras": [
            {
                "id": "heart",
                "title": "心经",
                "sourceURL": "https://cbeta.example/T0251",
                "sections": [
                    {"id": "heart-01", "heading": "照见五蕴", "interpretation": "第一段解释。"},
                    {"id": "heart-02", "heading": "色与空", "interpretation": "第二段解释。"},
                ],
                "interpretationAudio": {
                    "url": f"https://media.example/{digest}.m4a",
                    "sha256": digest,
                    "segments": [
                        {"sectionID": "heart-01", "start": 22.01, "end": 49.269},
                        {"sectionID": "heart-02", "start": 49.269, "end": 85.438},
                    ],
                },
            }
        ],
    }
    catalog_path = tmp_path / "catalog.json"
    output = tmp_path / "pack.json"
    catalog_path.write_text(json.dumps(catalog, ensure_ascii=False), encoding="utf-8")

    result = subprocess.run(
        [
            sys.executable,
            str(IMPORTER),
            "--catalog",
            str(catalog_path),
            "--audio-root",
            str(audio_root),
            "--input-pack",
            str(BASE_PACK),
            "--output",
            str(output),
            "--content-version",
            "test-v25",
            "--pack-id",
            "test-yijuan-v25",
            "--generated-at",
            "2026-09-29T12:00:00+08:00",
        ],
        capture_output=True,
        text=True,
        check=False,
    )

    assert result.returncode == 0, result.stderr
    pack = json.loads(output.read_text(encoding="utf-8"))
    audio_items = [item for item in pack["items"] if item["format"] == "audio"]
    assert [item["id"] for item in audio_items] == ["audio-yijuan-heart-01", "audio-yijuan-heart-02"]
    assert audio_items[0]["durationSeconds"] == 28
    assert audio_items[0]["content"]["media"]["clipStartMs"] == 22_010
    assert audio_items[0]["content"]["media"]["clipEndMs"] == 49_269
    assert audio_items[0]["content"]["media"]["byteSize"] == len(audio)
    assert audio_items[0]["content"]["media"]["transcript"] == "第一段解释。"
    assert audio_items[0]["content"]["source"] == {
        "title": "心经",
        "url": "https://cbeta.example/T0251",
    }
    assert pack["dailyPool"]["formatWeights"]["video"] == 0


def test_importer_rejects_a_missing_sha_named_local_asset(tmp_path: Path) -> None:
    catalog = {
        "contentVersion": 25,
        "sutras": [
            {
                "id": "heart",
                "title": "心经",
                "sourceURL": "https://cbeta.example/T0251",
                "sections": [{"id": "heart-01", "heading": "照见五蕴", "interpretation": "解释。"}],
                "interpretationAudio": {
                    "url": "https://media.example/" + "a" * 64 + ".m4a",
                    "sha256": "a" * 64,
                    "segments": [{"sectionID": "heart-01", "start": 0, "end": 20}],
                },
            }
        ],
    }
    catalog_path = tmp_path / "catalog.json"
    catalog_path.write_text(json.dumps(catalog, ensure_ascii=False), encoding="utf-8")

    result = subprocess.run(
        [
            sys.executable,
            str(IMPORTER),
            "--catalog",
            str(catalog_path),
            "--audio-root",
            str(tmp_path / "empty"),
            "--input-pack",
            str(BASE_PACK),
            "--output",
            str(tmp_path / "pack.json"),
        ],
        capture_output=True,
        text=True,
        check=False,
    )

    assert result.returncode != 0
    assert "missing local audio asset" in result.stderr
