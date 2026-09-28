from __future__ import annotations

from collections import Counter
import json
from pathlib import Path

from calm_content.compiler import DEFAULT_METHOD_WEIGHTS, compile_ready, load_editorial_files
from calm_content.contract import ContentMethod, MomentTemplate, RuntimeGuidedItem, decode_pack
from calm_content.editorial import EditorialStatus
from calm_content.editorial import validate_editorial
from calm_content.language_lint import lint_record
from calm_content.validation import ALLOWED_PALETTES, ALLOWED_STATES, ALLOWED_VISUAL_ANCHORS


REPO_ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = REPO_ROOT / "content-source" / "v2"
SOURCE_FILES = [
    SOURCE_DIR / "01-breathing.json",
    SOURCE_DIR / "02-sensory-grounding.json",
    SOURCE_DIR / "03-body-release.json",
    SOURCE_DIR / "04-emotion-labeling.json",
    SOURCE_DIR / "05-cognitive-calibration.json",
    SOURCE_DIR / "06-self-compassion.json",
    SOURCE_DIR / "07-micro-action-connection.json",
    SOURCE_DIR / "08-eastern-thought.json",
]
APPROVED_COUNTS = {
    ContentMethod.BREATHING: 10,
    ContentMethod.SENSORY_GROUNDING: 10,
    ContentMethod.BODY_RELEASE: 8,
    ContentMethod.EMOTION_LABELING: 8,
    ContentMethod.COGNITIVE_CALIBRATION: 8,
    ContentMethod.SELF_COMPASSION: 6,
    ContentMethod.MICRO_ACTION_CONNECTION: 6,
    ContentMethod.EASTERN_THOUGHT: 4,
}


def test_editorial_library_has_exact_approved_quota_and_coverage() -> None:
    records = load_editorial_files(SOURCE_FILES)

    assert len(records) == 60
    assert Counter(record.item.method for record in records) == APPROVED_COUNTS
    assert all(1 <= len(record.item.states) <= 3 for record in records)
    assert {state for record in records for state in record.item.states} == ALLOWED_STATES
    assert {record.item.template for record in records} == set(MomentTemplate)
    assert {record.item.palette_id for record in records} <= ALLOWED_PALETTES
    assert {record.item.visual_anchor_id for record in records} <= ALLOWED_VISUAL_ANCHORS
    assert len({record.item.id for record in records}) == 60
    assert len({(record.item.id, record.item.revision) for record in records}) == 60
    assert all(record.item.random_safe for record in records)
    assert all(validate_editorial(record) is None for record in records)
    assert all(lint_record(record) == () for record in records)


def test_reviewed_library_compiles_deterministically_without_editorial_metadata() -> None:
    records = load_editorial_files(SOURCE_FILES)

    first = compile_ready(records, "2026.09.28.1", DEFAULT_METHOD_WEIGHTS)
    second = compile_ready(records, "2026.09.28.1", DEFAULT_METHOD_WEIGHTS)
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

    assert register["gateStatus"] == "approved"
    assert len(register["items"]) == 60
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
