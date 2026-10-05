from __future__ import annotations

import json
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
CANDIDATE_NAME = "breathing-review.v3.json"
EXPECTED_IDS = [f"breathing-{index:03d}" for index in range(1, 11)]


def test_breathing_review_asset_is_deterministic_and_release_isolated() -> None:
    candidate = (
        REPO_ROOT
        / "android-app"
        / "app"
        / "src"
        / "breathingReview"
        / "assets"
        / CANDIDATE_NAME
    )
    candidate_bytes = candidate.read_bytes()
    pack = json.loads(candidate_bytes)

    assert candidate_bytes == (
        json.dumps(pack, ensure_ascii=False, sort_keys=True, indent=2) + "\n"
    ).encode()
    assert pack["schemaVersion"] == 3
    assert pack["packId"] == "danfang-breathing-review"
    assert pack["dailyPool"]["formatWeights"] == {
        "audio": 0,
        "breathing": 100,
        "text": 0,
        "video": 0,
    }
    assert [item["id"] for item in pack["items"]] == EXPECTED_IDS
    assert all(item["format"] == "breathing" for item in pack["items"])
    assert not (REPO_ROOT / "contracts" / "bundled" / CANDIDATE_NAME).exists()
    assert not (REPO_ROOT / "android-app" / "app" / "src" / "main" / "assets" / CANDIDATE_NAME).exists()
    assert not (REPO_ROOT / "android-app" / "app" / "src" / "debug" / "assets" / CANDIDATE_NAME).exists()

    merged_root = REPO_ROOT / "android-app" / "app" / "build" / "intermediates" / "assets"
    for build_type in ("formalDelivery", "release"):
        build_root = merged_root / build_type
        if build_root.exists():
            assert not list(build_root.rglob(CANDIDATE_NAME))
