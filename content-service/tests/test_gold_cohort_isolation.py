from __future__ import annotations

from pathlib import Path

from calm_content.gold_cohort import GOLD_COHORT_GROUPS


ROOT = Path(__file__).resolve().parents[2]


def test_gold_cohort_does_not_leak_into_production_or_android_inputs() -> None:
    forbidden_roots = (
        ROOT / "contracts" / "bundled",
        ROOT / "android-app" / "app" / "src" / "main" / "assets",
        ROOT / "android-app" / "app" / "src" / "debug" / "assets",
        ROOT / "content-service" / "public",
        ROOT / "ops" / "content-platform",
    )
    needles = {
        "danfang-gold-cohort-01",
        "gold-cohort-01.v4.json",
        *(item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids),
    }
    leaks: list[str] = []
    for root in forbidden_roots:
        if not root.exists():
            continue
        for path in root.rglob("*"):
            if not path.is_file():
                continue
            try:
                text = path.read_text(encoding="utf-8")
            except (OSError, UnicodeDecodeError):
                continue
            matched = sorted(needle for needle in needles if needle in text)
            if matched:
                leaks.append(f"{path.relative_to(ROOT)}: {', '.join(matched)}")
    assert leaks == []


def test_production_manifests_do_not_reference_gold_review_pack() -> None:
    manifests = [
        *ROOT.glob("contracts/**/*manifest*.json"),
        *ROOT.glob("content-service/public/**/*manifest*.json"),
    ]
    for manifest in manifests:
        text = manifest.read_text(encoding="utf-8")
        assert "gold-cohort" not in text
        assert "danfang-gold" not in text
