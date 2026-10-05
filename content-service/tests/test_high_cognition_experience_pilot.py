from __future__ import annotations

import json
from datetime import datetime, timezone
from pathlib import Path

from calm_content.compiler import compile_review_v4, load_editorial_files
from calm_content.contract import ContentFormat, RuntimeGuidedItem, decode_pack
from calm_content.editorial import EditorialStatus


REPO_ROOT = Path(__file__).resolve().parents[2]
SOURCE_ROOT = REPO_ROOT / "content-source" / "high-cognition-experience-pilot"
GROUPS = {
    "01-buddhist-observation.json": 5,
    "02-cognitive-unhooking.json": 5,
    "03-phenomenology.json": 4,
    "04-systems.json": 3,
    "05-procedural.json": 3,
}
BUDDHIST_IDS = {
    "hc3-dependent-conditions-001",
    "hc3-two-truths-action-001",
    "hc3-nonself-process-001",
    "hc3-nonabiding-thought-001",
    "hc3-compassion-second-arrow-001",
}


def _records():
    return load_editorial_files([SOURCE_ROOT / name for name in GROUPS])


def _existing_candidate_ids() -> set[str]:
    paths = sorted((REPO_ROOT / "content-source" / "content-v2-pilot").glob("*.json"))
    return {record.item.id for record in load_editorial_files(paths)}


def _formal_ids() -> set[str]:
    root = json.loads((REPO_ROOT / "contracts" / "bundled" / "initial-pack.v3.json").read_text())
    return {item["id"] for item in root["items"]}


def test_candidate_has_exact_quota_unique_ids_and_is_isolated() -> None:
    records = _records()

    assert len(records) == 20
    ids = [record.item.id for record in records]
    assert len(set(ids)) == 20
    for filename, count in GROUPS.items():
        assert len(load_editorial_files([SOURCE_ROOT / filename])) == count
    assert not set(ids) & _existing_candidate_ids()
    assert not set(ids) & _formal_ids()


def test_candidate_has_exact_ten_text_and_ten_experience_records() -> None:
    records = _records()

    formats = [record.item.format for record in records]
    assert formats.count(ContentFormat.TEXT) == 10
    assert formats.count(ContentFormat.EXPERIENCE) == 10
    assert set(formats) == {ContentFormat.TEXT, ContentFormat.EXPERIENCE}


def test_every_record_is_unapproved_random_safe_and_auditable() -> None:
    for record in _records():
        assert record.status is EditorialStatus.EDITORIAL_REVIEW
        assert record.item.random_safe is True
        assert record.cognitive_load in {"low", "medium"}
        assert record.method_rationale.strip()
        assert record.risk_notes
        assert all(note.strip() for note in record.risk_notes)
        evidence = record.review_evidence
        assert evidence.editorial_decision is None
        assert evidence.safety_decision is None
        assert evidence.source_decision is None
        assert evidence.reviewer_role is None
        assert evidence.review_date is None


def test_five_buddhist_records_keep_product_copy_source_and_note_separate() -> None:
    records = {record.item.id: record for record in _records()}

    assert BUDDHIST_IDS <= records.keys()
    for item_id in BUDDHIST_IDS:
        item = records[item_id].item
        assert isinstance(item, RuntimeGuidedItem)
        assert item.source is not None
        assert item.main_text.strip()
        assert item.source.title.strip()
        assert item.source.original_text.strip()
        assert item.source.modern_note and item.source.modern_note.strip()
        assert "CBETA" in item.source.citation
        assert "行號" in item.source.citation
        assert item.source.rights == "public_domain"
        assert item.source.original_text not in item.main_text


def test_candidate_contains_no_audio_video_or_external_asset_url() -> None:
    rendered = "\n".join(
        (SOURCE_ROOT / filename).read_text(encoding="utf-8") for filename in GROUPS
    )
    lowered = rendered.lower()

    assert '"format": "audio"' not in lowered
    assert '"format": "video"' not in lowered
    assert '"url": "http' not in lowered
    assert '"asseturl"' not in lowered
    assert '"audiourl"' not in lowered
    assert '"videourl"' not in lowered


def test_all_candidates_compile_into_one_structurally_valid_review_pack() -> None:
    payload = compile_review_v4(
        _records(),
        content_version="2026.10.05.3",
        pack_id="danfang-high-cognition-experience-review",
        generated_at=datetime(2026, 10, 5, 9, 0, tzinfo=timezone.utc),
    )

    pack = decode_pack(payload)
    assert pack.schema_version == 4
    assert len(pack.items) == 20


def test_review_register_covers_every_item_without_claiming_human_approval() -> None:
    register = json.loads((SOURCE_ROOT / "review-register.json").read_text(encoding="utf-8"))
    source_ids = {record.item.id for record in _records()}

    assert register["gateStatus"] == "awaiting_human_review"
    assert {item["itemId"] for item in register["items"]} == source_ids
    assert len(register["items"]) == 20
    assert sum(item["sourceReviewRequired"] for item in register["items"]) == 5
    assert all(value is None for value in register["humanReview"].values())
