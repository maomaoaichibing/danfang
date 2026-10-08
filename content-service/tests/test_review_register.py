from __future__ import annotations

from dataclasses import replace
import json
from pathlib import Path

import pytest

from calm_content.cli import main
from calm_content.contract import ContractError
from calm_content.gold_cohort import GOLD_COHORT_GROUPS, load_gold_cohort
from calm_content.review_register import (
    PrimaryDecision,
    ReviewFlag,
    load_review_register,
    render_reader_review,
    validate_review_register,
)


ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = ROOT / "content-source" / "gold-cohort-01"
REGISTER_PATH = SOURCE_DIR / "review-register.json"


def test_register_records_confirmed_human_review_batches_and_leaves_rest_pending() -> None:
    cohort = load_gold_cohort(SOURCE_DIR)
    register = load_review_register(REGISTER_PATH)
    validate_review_register(register, cohort)
    assert register.schema_version == 1
    assert register.library_revision == "gold-cohort-01"
    assert register.gate_status == "in_review"
    assert tuple(entry.item_id for entry in register.entries) == tuple(
        item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids
    )
    expected_flags = {
        "gold-dependent-second-order-001": (ReviewFlag.SOURCE_CHECK,),
        "gold-nonself-process-001": (ReviewFlag.SOURCE_CHECK, ReviewFlag.SAFETY_CHECK),
        "gold-emptiness-naming-001": (ReviewFlag.SOURCE_CHECK,),
        "gold-impermanence-maintenance-001": (ReviewFlag.SOURCE_CHECK,),
        "gold-second-arrow-001": (ReviewFlag.SOURCE_CHECK,),
        "gold-falsifiable-forecast-001": (),
        "gold-safety-evidence-001": (ReviewFlag.SAFETY_CHECK,),
        "gold-base-rate-001": (),
        "gold-uncertainty-budget-001": (),
        "gold-model-update-001": (),
        "gold-sensation-interpretation-001": (),
        "gold-attention-salience-001": (),
        "gold-experience-layers-001": (),
        "gold-before-naming-001": (ReviewFlag.SAFETY_CHECK,),
        "gold-observer-language-001": (),
        "gold-feedback-loop-001": (),
        "gold-control-influence-observe-001": (),
        "gold-reversible-decision-001": (),
        "gold-zero-risk-001": (),
        "gold-time-horizon-001": (),
        "gold-understanding-not-excusing-001": (),
        "gold-relationship-conditions-001": (),
        "gold-failure-event-story-001": (),
        "gold-self-over-time-001": (),
        "gold-accountability-continuity-001": (),
        "gold-boundary-protocol-001": (),
        "gold-repair-specificity-001": (),
        "gold-identity-as-model-001": (),
        "gold-finitude-priority-001": (),
        "gold-next-honest-action-001": (),
    }
    expected_dates = {
        "gold-nonself-process-001": "2026-10-07T21:39:56+08:00",
        "gold-emptiness-naming-001": "2026-10-07T21:39:56+08:00",
        "gold-safety-evidence-001": "2026-10-07T21:39:56+08:00",
        "gold-before-naming-001": "2026-10-07T21:39:56+08:00",
        "gold-dependent-second-order-001": "2026-10-07T21:56:39+08:00",
        "gold-base-rate-001": "2026-10-07T21:56:39+08:00",
        "gold-uncertainty-budget-001": "2026-10-07T21:56:39+08:00",
        "gold-attention-salience-001": "2026-10-07T21:56:39+08:00",
        "gold-experience-layers-001": "2026-10-07T21:56:39+08:00",
        "gold-control-influence-observe-001": "2026-10-08T07:14:51+08:00",
        "gold-reversible-decision-001": "2026-10-08T07:14:51+08:00",
        "gold-understanding-not-excusing-001": "2026-10-08T07:14:51+08:00",
        "gold-relationship-conditions-001": "2026-10-08T07:14:51+08:00",
        "gold-failure-event-story-001": "2026-10-08T07:14:51+08:00",
        "gold-impermanence-maintenance-001": "2026-10-08T08:13:44+08:00",
        "gold-second-arrow-001": "2026-10-08T08:13:44+08:00",
        "gold-falsifiable-forecast-001": "2026-10-08T08:13:44+08:00",
        "gold-model-update-001": "2026-10-08T08:13:44+08:00",
        "gold-self-over-time-001": "2026-10-08T08:13:44+08:00",
        "gold-sensation-interpretation-001": "2026-10-08T08:30:01+08:00",
        "gold-observer-language-001": "2026-10-08T08:30:01+08:00",
        "gold-feedback-loop-001": "2026-10-08T08:30:01+08:00",
        "gold-zero-risk-001": "2026-10-08T08:30:01+08:00",
        "gold-time-horizon-001": "2026-10-08T08:30:01+08:00",
        "gold-accountability-continuity-001": "2026-10-08T08:36:59+08:00",
        "gold-boundary-protocol-001": "2026-10-08T08:36:59+08:00",
        "gold-repair-specificity-001": "2026-10-08T08:36:59+08:00",
        "gold-identity-as-model-001": "2026-10-08T08:36:59+08:00",
        "gold-finitude-priority-001": "2026-10-08T08:36:59+08:00",
        "gold-next-honest-action-001": "2026-10-08T08:36:59+08:00",
    }
    reviewed = {
        entry.item_id: entry
        for entry in register.entries
        if entry.primary_decision is not None
    }
    assert set(reviewed) == set(expected_flags)
    for item_id, flags in expected_flags.items():
        entry = reviewed[item_id]
        assert entry.primary_decision is PrimaryDecision.KEEP
        assert entry.flags == flags
        assert entry.reviewer_role == "产品负责人"
        assert entry.review_date is not None
        assert entry.review_date.isoformat() == expected_dates[item_id]
        assert entry.safety_decision is None
        assert entry.source_decision is None
        assert entry.note is None

    for entry in register.entries:
        if entry.item_id in expected_flags:
            continue
        assert entry.primary_decision is None
        assert entry.flags == ()
        assert entry.safety_decision is None
        assert entry.source_decision is None
        assert entry.reviewer_role is None
        assert entry.review_date is None
        assert entry.note is None


def test_register_rejects_duplicate_extra_missing_and_cross_file_mismatch() -> None:
    cohort = load_gold_cohort(SOURCE_DIR)
    register = load_review_register(REGISTER_PATH)
    first, second, *rest = register.entries

    with pytest.raises(ContractError, match="duplicate_review_id"):
        validate_review_register(replace(register, entries=(first, first, *rest)), cohort)
    with pytest.raises(ContractError, match="missing_review_id"):
        validate_review_register(replace(register, entries=(first, *rest)), cohort)
    extra = replace(first, item_id="gold-extra-001")
    with pytest.raises(ContractError, match="unexpected_review_id"):
        validate_review_register(replace(register, entries=(extra, second, *rest)), cohort)
    wrong_file = replace(first, source_file="06-time-identity-existence.json")
    with pytest.raises(ContractError, match="review_source_file_mismatch"):
        validate_review_register(replace(register, entries=(wrong_file, second, *rest)), cohort)
    wrong_requirement = replace(first, source_review_required=False)
    with pytest.raises(ContractError, match="review_source_requirement_mismatch"):
        validate_review_register(replace(register, entries=(wrong_requirement, second, *rest)), cohort)


def test_primary_decision_and_multi_flags_are_independent() -> None:
    cohort = load_gold_cohort(SOURCE_DIR)
    register = load_review_register(REGISTER_PATH)
    changed = replace(
        register.entries[0],
        primary_decision=PrimaryDecision.REVISE,
        flags=(ReviewFlag.SOURCE_CHECK, ReviewFlag.SAFETY_CHECK),
    )
    validate_review_register(
        replace(register, entries=(changed, *register.entries[1:])),
        cohort,
    )


@pytest.mark.parametrize(
    ("field", "value", "code"),
    (
        ("primaryDecision", "approve", "invalid_primary_decision"),
        ("flags", ["unknown"], "invalid_review_flag"),
        ("reviewDate", "2026-10-07T12:00:00", "invalid_review_date"),
        ("safetyDecision", "", "invalid_review_string"),
    ),
)
def test_decoder_rejects_invalid_values(
    tmp_path: Path, field: str, value: object, code: str
) -> None:
    payload = json.loads(REGISTER_PATH.read_text(encoding="utf-8"))
    payload["entries"][0][field] = value
    path = tmp_path / "register.json"
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    with pytest.raises(ContractError) as caught:
        load_review_register(path)
    assert caught.value.code == code


def test_decoder_rejects_unknown_root_and_entry_keys(tmp_path: Path) -> None:
    payload = json.loads(REGISTER_PATH.read_text(encoding="utf-8"))
    payload["unknown"] = True
    path = tmp_path / "register.json"
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    with pytest.raises(ContractError, match="unknown_review_key"):
        load_review_register(path)

    del payload["unknown"]
    payload["entries"][0]["unknown"] = True
    path.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    with pytest.raises(ContractError, match="unknown_review_key"):
        load_review_register(path)


def test_reader_review_is_deterministic_and_exposes_every_review_layer() -> None:
    cohort = load_gold_cohort(SOURCE_DIR)
    register = load_review_register(REGISTER_PATH)
    first = render_reader_review(cohort, register)
    second = render_reader_review(cohort, register)
    assert first == second
    text = first.decode("utf-8")
    positions = [text.index(f"# {filename}") for filename in GOLD_COHORT_GROUPS]
    assert positions == sorted(positions)
    for record in cohort.records:
        assert f"## {record.item.id}" in text
        assert record.item.main_text in text
        assert record.item.instruction_text in text
        assert record.item.support_text in text
        assert record.method_rationale in text
        assert "；".join(record.risk_notes) in text
    sourced = cohort.records[0]
    assert sourced.item.source.original_text in text
    assert sourced.item.source.modern_note in text
    for label in (
        "主决定：",
        "复核标记：",
        "安全决定：",
        "来源决定：",
        "审核角色：",
        "审核日期：",
        "审核备注：",
    ):
        assert label in text


def test_reader_review_cli_writes_the_same_payload(tmp_path: Path) -> None:
    output = tmp_path / "reader-review.md"
    assert main([
        "reader-review",
        str(SOURCE_DIR),
        "--register",
        str(REGISTER_PATH),
        "--output",
        str(output),
    ]) == 0
    cohort = load_gold_cohort(SOURCE_DIR)
    register = load_review_register(REGISTER_PATH)
    assert output.read_bytes() == render_reader_review(cohort, register)
