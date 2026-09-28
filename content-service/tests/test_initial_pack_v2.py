from __future__ import annotations

from collections import Counter
from pathlib import Path

import pytest

from calm_content.compiler import DEFAULT_METHOD_WEIGHTS, compile_ready, load_editorial_files
from calm_content.contract import ContentMethod, ContractError, MomentTemplate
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


def test_unreviewed_library_cannot_compile_as_a_runtime_pack() -> None:
    records = load_editorial_files(SOURCE_FILES)

    with pytest.raises(ContractError) as caught:
        compile_ready(records, "2026.09.28.1", DEFAULT_METHOD_WEIGHTS)

    assert caught.value.code == "non_ready_record"
