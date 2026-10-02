from __future__ import annotations

from collections import Counter
import json
from pathlib import Path

from calm_content.compiler import DEFAULT_METHOD_WEIGHTS, compile_ready, load_editorial_files
from calm_content.contract import (
    ContentMethod,
    MomentTemplate,
    RuntimeBreathingItem,
    RuntimeGuidedItem,
    decode_pack,
)
from calm_content.editorial import EditorialStatus
from calm_content.editorial import validate_editorial
from calm_content.language_lint import lint_record
from calm_content.validation import ALLOWED_PALETTES, ALLOWED_STATES, ALLOWED_VISUAL_ANCHORS


REPO_ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = REPO_ROOT / "content-source" / "v2"
SOURCE_FILES = [
    SOURCE_DIR / "01-breathing.json",
    SOURCE_DIR / "02-buddhist-insight.json",
    SOURCE_DIR / "03-epistemic-inquiry.json",
]
APPROVED_COUNTS = {
    ContentMethod.BREATHING: 10,
    ContentMethod.SENSORY_GROUNDING: 0,
    ContentMethod.BODY_RELEASE: 0,
    ContentMethod.EMOTION_LABELING: 0,
    ContentMethod.COGNITIVE_CALIBRATION: 12,
    ContentMethod.SELF_COMPASSION: 0,
    ContentMethod.MICRO_ACTION_CONNECTION: 0,
    ContentMethod.EASTERN_THOUGHT: 38,
}

APPROVED_THEME_QUOTAS = {
    "impermanence": 8,
    "conditions": 8,
    "nonself": 8,
    "grasping": 8,
    "emptiness": 6,
    "epistemic": 6,
    "compassion": 6,
}


def test_editorial_library_has_exact_approved_quota_and_coverage() -> None:
    records = load_editorial_files(SOURCE_FILES)

    assert len(records) == 60
    assert Counter(record.item.method for record in records) == Counter(APPROVED_COUNTS)
    assert all(1 <= len(record.item.states) <= 3 for record in records)
    assert {state for record in records for state in record.item.states} == ALLOWED_STATES
    assert {record.item.template for record in records} == {
        MomentTemplate.BREATH_ORB,
        MomentTemplate.REFLECTION,
        MomentTemplate.WISDOM,
    }
    assert {record.item.palette_id for record in records} <= ALLOWED_PALETTES
    assert {record.item.visual_anchor_id for record in records} <= ALLOWED_VISUAL_ANCHORS
    assert len({record.item.id for record in records}) == 60
    assert len({(record.item.id, record.item.revision) for record in records}) == 60
    assert all(record.item.random_safe for record in records)
    assert all(validate_editorial(record) is None for record in records)
    assert all(lint_record(record) == () for record in records)


def test_non_breathing_library_implements_the_approved_high_cognition_contract() -> None:
    records = load_editorial_files(SOURCE_FILES)
    non_breathing = [record for record in records if record.item.method is not ContentMethod.BREATHING]

    assert Counter(record.item.id.rsplit("-", 1)[0] for record in non_breathing) == APPROVED_THEME_QUOTAS
    assert all(record.item.revision >= 2 for record in non_breathing)
    assert all("？" in record.item.instruction_text for record in non_breathing)
    assert all(record.item.support_text for record in non_breathing)
    assert not any(
        phrase in "".join(
            (
                record.item.main_text,
                record.item.instruction_text,
                record.item.support_text or "",
            )
        )
        for record in non_breathing
        for phrase in ("想开", "接纳自己", "你已经很不容易", "一切都会好起来")
    )

    buddhist = [record for record in non_breathing if record.item.method is ContentMethod.EASTERN_THOUGHT]
    assert len(buddhist) == 38
    assert all(record.item.template is MomentTemplate.WISDOM for record in buddhist)
    assert all(record.item.source is not None for record in buddhist)
    assert all(record.item.source.rights == "public_domain" for record in buddhist if record.item.source)

    inquiries = [
        record for record in non_breathing if record.item.method is ContentMethod.COGNITIVE_CALIBRATION
    ]
    assert len(inquiries) == 12
    assert all(record.item.template is MomentTemplate.REFLECTION for record in inquiries)
    assert all(record.item.source is None for record in inquiries)


def test_breathing_library_offers_multiple_gentle_models_with_optional_short_holds() -> None:
    records = load_editorial_files(SOURCE_FILES)
    breathing = [
        record.item for record in records if isinstance(record.item, RuntimeBreathingItem)
    ]
    models = {
        (item.inhale_seconds, item.hold_seconds, item.exhale_seconds)
        for item in breathing
    }

    assert len(breathing) == 10
    assert len(models) >= 6
    assert {item.hold_seconds for item in breathing} == {0, 1, 2}
    assert all(item.inhale_text == "吸气" and item.exhale_text == "呼气" for item in breathing)

    compiled = decode_pack(compile_ready(records, "2026.10.02.1", DEFAULT_METHOD_WEIGHTS))
    compiled_models = {
        (item.inhale_seconds, item.hold_seconds, item.exhale_seconds)
        for item in compiled.items
        if isinstance(item, RuntimeBreathingItem)
    }
    assert compiled_models == models


def test_reviewed_library_compiles_deterministically_without_editorial_metadata() -> None:
    records = load_editorial_files(SOURCE_FILES)

    first = compile_ready(records, "2026.09.28.2", DEFAULT_METHOD_WEIGHTS)
    second = compile_ready(records, "2026.09.28.2", DEFAULT_METHOD_WEIGHTS)
    pack = decode_pack(first)

    assert first == second
    assert len(pack.items) == 60
    assert all(record.status is EditorialStatus.READY for record in records)
    assert b"reviewEvidence" not in first
    assert b"methodRationale" not in first
    assert b"riskNotes" not in first
    assert all(
        item.source is not None
        and all(
            (
                item.source.title.strip(),
                item.source.original_text.strip(),
                item.source.citation.strip(),
                item.source.rights.strip(),
            )
        )
        for item in pack.items
        if isinstance(item, RuntimeGuidedItem) and item.method is ContentMethod.EASTERN_THOUGHT
    )
    assert len(json.loads(first)["items"]) == 60


def test_review_register_contains_human_decisions_for_every_revision() -> None:
    register = json.loads((SOURCE_DIR / "review-register.json").read_bytes())
    records = load_editorial_files(SOURCE_FILES)
    expected_revisions = {record.item.id: record.item.revision for record in records}

    assert register["gateStatus"] == "approved"
    assert len(register["items"]) == 60
    assert {item["itemId"]: item["revision"] for item in register["items"]} == expected_revisions
    assert all(item["currentStatus"] == "ready" for item in register["items"])
    assert all(item["humanReview"]["editorialDecision"] == "approved" for item in register["items"])
    assert all(item["humanReview"]["safetyDecision"] == "approved" for item in register["items"])
    assert all(item["humanReview"]["reviewerRole"] for item in register["items"])
    assert all(item["humanReview"]["reviewDate"] for item in register["items"])
    assert all(item["humanReview"]["note"] for item in register["items"])
    assert all(
        not item["sourceReviewRequired"]
        or item["humanReview"]["sourceDecision"] == "approved"
        for item in register["items"]
    )
