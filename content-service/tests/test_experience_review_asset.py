from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path

from calm_content.compiler import compile_review_v4, load_editorial_files


REPO_ROOT = Path(__file__).resolve().parents[2]


def test_high_cognition_review_asset_is_deterministic_and_release_isolated() -> None:
    source_root = REPO_ROOT / "content-source" / "high-cognition-experience-pilot"
    source_paths = [
        source_root / name
        for name in (
            "01-buddhist-observation.json",
            "02-cognitive-unhooking.json",
            "03-phenomenology.json",
            "04-systems.json",
            "05-procedural.json",
        )
    ]
    candidate_name = "high-cognition-experience.v4.json"
    candidate = (
        REPO_ROOT
        / "android-app"
        / "app"
        / "src"
        / "experienceReview"
        / "assets"
        / candidate_name
    )
    expected = compile_review_v4(
        load_editorial_files(source_paths),
        content_version="2026.10.05.3",
        pack_id="danfang-high-cognition-experience-review",
        generated_at=datetime(2026, 10, 5, 9, 0, tzinfo=timezone.utc),
    )

    assert candidate.read_bytes() == expected
    assert not (REPO_ROOT / "contracts" / "bundled" / candidate_name).exists()
    assert not (REPO_ROOT / "android-app" / "app" / "src" / "main" / "assets" / candidate_name).exists()
    assert not (REPO_ROOT / "android-app" / "app" / "src" / "debug" / "assets" / candidate_name).exists()

    merged_root = REPO_ROOT / "android-app" / "app" / "build" / "intermediates" / "assets"
    for build_type in ("formalDelivery", "release"):
        build_root = merged_root / build_type
        if build_root.exists():
            assert not list(build_root.rglob(candidate_name))
